package com.newnet.android.ui.network

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.NewNetApplication
import com.newnet.android.core.network.ConnectionInfo
import com.newnet.android.core.network.ConnectivityEvent
import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.core.network.PortalStatus
import com.newnet.android.core.network.PublicIpHistoryEntry
import com.newnet.android.core.network.SpeedTestHistoryEntry
import com.newnet.android.data.network.ConnectionInfoProvider
import com.newnet.android.data.network.SpeedTestClient
import com.newnet.android.data.network.SpeedTestPhase
import com.newnet.android.data.network.SpeedTestResult
import com.newnet.android.service.KeepAwakeController
import com.newnet.android.service.KeepAwakeRuntimeState
import com.newnet.android.service.LiveTrafficState
import com.newnet.android.service.NetworkSpeedService
import com.newnet.android.widget.ConnectionWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NetworkUiState(
    val speedTest: SpeedTestResult = SpeedTestResult(),
    val liveTraffic: LiveTrafficState = LiveTrafficState(),
    val liveSpeedEnabled: Boolean = false,
    val keepAwakeEnabled: Boolean = false,
    val keepAwakeRuntime: KeepAwakeRuntimeState = KeepAwakeRuntimeState(),
    val isOnline: Boolean = true,
    val connectionInfo: ConnectionInfo = ConnectionInfo(),
    val publicIpBusy: Boolean = false,
    val publicIpError: String? = null,
    val portalStatus: PortalStatus = PortalStatus.UNKNOWN,
    val portalBusy: Boolean = false,
    val speedTestHistory: List<SpeedTestHistoryEntry> = emptyList(),
    val publicIpHistory: List<PublicIpHistoryEntry> = emptyList(),
    val connectivityEvents: List<ConnectivityEvent> = emptyList(),
)

class NetworkViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NewNetApplication
    private val speedTestClient = SpeedTestClient()
    private val connectionProvider = ConnectionInfoProvider(application)
    private val speedTestState = MutableStateFlow(SpeedTestResult())
    private val connectionState = MutableStateFlow(connectionProvider.snapshotLocal())
    private val publicIpBusy = MutableStateFlow(false)
    private val publicIpError = MutableStateFlow<String?>(null)
    private val portalStatus = MutableStateFlow(PortalStatus.UNKNOWN)
    private val portalBusy = MutableStateFlow(false)
    private var testJob: Job? = null

    init {
        viewModelScope.launch {
            app.connectivityMonitor.isOnline.collect { online ->
                val prev = connectionState.value
                val snap = connectionProvider.snapshotLocal()
                connectionState.value = if (online) {
                    snap.copy(
                        publicIp = prev.publicIp,
                        edgePop = prev.edgePop,
                        countryCode = prev.countryCode,
                    )
                } else {
                    portalStatus.value = if (snap.isCaptivePortal) PortalStatus.CAPTIVE_PORTAL else PortalStatus.UNKNOWN
                    snap
                }
                if (!online) publicIpError.value = null
                ConnectionWidgetProvider.refreshAll(app)
            }
        }
    }

    private data class ConnMeta(
        val info: ConnectionInfo,
        val busy: Boolean,
        val error: String?,
        val portal: PortalStatus,
        val portalBusy: Boolean,
    )

    private val connMeta = combine(
        connectionState,
        publicIpBusy,
        publicIpError,
        portalStatus,
        portalBusy,
        ::ConnMeta,
    )

    val uiState: StateFlow<NetworkUiState> = combine(
        speedTestState,
        NetworkSpeedService.trafficState,
        KeepAwakeController.runtimeState,
        app.settingsStore.settings,
        combine(
            app.connectivityMonitor.isOnline,
            connMeta,
            app.connectivityMonitor.events,
        ) { online, meta, events -> Triple(online, meta, events) },
    ) { test, traffic, awakeRuntime, settings, (online, meta, events) ->
        val normalizedTest = when {
            online && test.phase == SpeedTestPhase.ERROR && test.errorMessage == "No internet" -> {
                test.copy(phase = SpeedTestPhase.IDLE, errorMessage = null)
            }
            test.phase == SpeedTestPhase.ERROR && !test.errorMessage.isNullOrBlank() -> {
                test.copy(errorMessage = FriendlyNetworkError.fromMessage(test.errorMessage))
            }
            else -> test
        }
        val infoWithCachedPublic = if (meta.info.publicIp == null && settings.lastPublicIp.isNotBlank()) {
            meta.info.copy(
                publicIp = settings.lastPublicIp,
                edgePop = settings.lastEdgePop.ifBlank { null },
                countryCode = settings.lastCountryCode.ifBlank { null },
            )
        } else {
            meta.info
        }
        NetworkUiState(
            speedTest = normalizedTest,
            liveTraffic = traffic,
            liveSpeedEnabled = settings.liveSpeedEnabled || traffic.isRunning,
            keepAwakeEnabled = settings.keepAwakeEnabled || awakeRuntime.isActive,
            keepAwakeRuntime = awakeRuntime,
            isOnline = online,
            connectionInfo = infoWithCachedPublic,
            publicIpBusy = meta.busy,
            publicIpError = if (online) meta.error else null,
            portalStatus = meta.portal,
            portalBusy = meta.portalBusy,
            speedTestHistory = settings.speedTestHistory,
            publicIpHistory = settings.publicIpHistory,
            connectivityEvents = events,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NetworkUiState(
            isOnline = app.connectivityMonitor.checkCurrentlyOnline(),
            connectionInfo = connectionProvider.snapshotLocal(),
        ),
    )

    fun refreshConnectionInfo() {
        val local = connectionProvider.snapshotLocal()
        connectionState.value = local
        if (!app.connectivityMonitor.checkCurrentlyOnline()) {
            publicIpError.value = null
            ConnectionWidgetProvider.refreshAll(app)
            return
        }
        if (publicIpBusy.value) return
        viewModelScope.launch {
            publicIpBusy.value = true
            publicIpError.value = null
            connectionProvider.fetchPublicTrace()
                .onSuccess { trace ->
                    val latest = connectionProvider.snapshotLocal()
                    connectionState.value = latest.copy(
                        publicIp = trace.ip,
                        edgePop = trace.colo,
                        countryCode = trace.loc,
                    )
                    trace.ip?.let { ip ->
                        app.settingsStore.recordPublicIp(
                            PublicIpHistoryEntry(
                                ip = ip,
                                edgePop = trace.colo,
                                countryCode = trace.loc,
                                transport = latest.transport,
                                timestampEpochMs = System.currentTimeMillis(),
                            ),
                        )
                    }
                    ConnectionWidgetProvider.refreshAll(app)
                }
                .onFailure { err ->
                    publicIpError.value = FriendlyNetworkError.from(err)
                }
            publicIpBusy.value = false
        }
    }

    fun checkCaptivePortal() {
        if (portalBusy.value) return
        viewModelScope.launch {
            portalBusy.value = true
            portalStatus.value = connectionProvider.checkCaptivePortal()
            connectionState.value = connectionProvider.snapshotLocal().copy(
                publicIp = connectionState.value.publicIp,
                edgePop = connectionState.value.edgePop,
                countryCode = connectionState.value.countryCode,
            )
            portalBusy.value = false
        }
    }

    fun clearSpeedTestHistory() {
        viewModelScope.launch { app.settingsStore.clearSpeedTestHistory() }
    }

    fun clearPublicIpHistory() {
        viewModelScope.launch { app.settingsStore.clearPublicIpHistory() }
    }

    fun clearConnectivityEvents() {
        app.connectivityMonitor.clearEvents()
    }

    fun toggleSpeedTest() {
        val currentPhase = speedTestState.value.phase
        if (currentPhase == SpeedTestPhase.PING ||
            currentPhase == SpeedTestPhase.DOWNLOAD ||
            currentPhase == SpeedTestPhase.UPLOAD
        ) {
            testJob?.cancel()
            testJob = null
            speedTestState.value = speedTestState.value.copy(phase = SpeedTestPhase.IDLE, liveMbps = 0.0, progress = 0f)
            return
        }

        if (!app.connectivityMonitor.checkCurrentlyOnline()) {
            speedTestState.value = speedTestState.value.copy(
                phase = SpeedTestPhase.IDLE,
                liveMbps = 0.0,
                progress = 0f,
                errorMessage = null,
            )
            return
        }

        testJob = viewModelScope.launch {
            speedTestClient.runTest { update ->
                speedTestState.value = if (update.phase == SpeedTestPhase.ERROR) {
                    update.copy(errorMessage = FriendlyNetworkError.fromMessage(update.errorMessage))
                } else {
                    update
                }
                if (update.phase == SpeedTestPhase.DONE) {
                    viewModelScope.launch {
                        app.settingsStore.setLastSpeedTest(
                            pingMs = update.pingMs.toInt(),
                            downloadMbps = update.downloadMbps,
                            uploadMbps = update.uploadMbps,
                        )
                        app.settingsStore.recordSpeedTestHistory(
                            SpeedTestHistoryEntry(
                                timestampEpochMs = System.currentTimeMillis(),
                                pingMs = update.pingMs,
                                jitterMs = update.jitterMs,
                                loadedDownloadPingMs = update.loadedDownloadPingMs,
                                loadedUploadPingMs = update.loadedUploadPingMs,
                                downloadMbps = update.downloadMbps,
                                uploadMbps = update.uploadMbps,
                            ),
                        )
                        // Also refresh public IP snapshot & record IP change if online
                        connectionProvider.fetchPublicTrace().onSuccess { trace ->
                            val latest = connectionProvider.snapshotLocal()
                            connectionState.value = latest.copy(
                                publicIp = trace.ip,
                                edgePop = trace.colo,
                                countryCode = trace.loc,
                            )
                            trace.ip?.let { ip ->
                                app.settingsStore.recordPublicIp(
                                    PublicIpHistoryEntry(
                                        ip = ip,
                                        edgePop = trace.colo,
                                        countryCode = trace.loc,
                                        transport = latest.transport,
                                        timestampEpochMs = System.currentTimeMillis(),
                                    ),
                                )
                            }
                        }
                        com.newnet.android.widget.NetworkSpeedWidgetProvider.refreshAll(app)
                        ConnectionWidgetProvider.refreshAll(app)
                    }
                }
            }
        }
    }

    fun setLiveSpeedEnabled(enabled: Boolean) {
        viewModelScope.launch {
            app.settingsStore.setLiveSpeedEnabled(enabled)
            val context = getApplication<Application>()
            if (enabled) {
                val intent = Intent(context, NetworkSpeedService::class.java).apply {
                    action = NetworkSpeedService.ACTION_START
                }
                ContextCompat.startForegroundService(context, intent)
            } else {
                val intent = Intent(context, NetworkSpeedService::class.java).apply {
                    action = NetworkSpeedService.ACTION_STOP
                }
                context.startService(intent)
            }
            com.newnet.android.widget.NetworkSpeedWidgetProvider.refreshAll(context)
        }
    }

    fun setKeepAwakeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled) {
                KeepAwakeController.activate(getApplication(), minutes = 0)
            } else {
                KeepAwakeController.deactivate(getApplication())
            }
        }
    }

    fun selectKeepAwakePreset(minutes: Int) {
        viewModelScope.launch {
            val runtime = uiState.value.keepAwakeRuntime
            val isTimedActive = uiState.value.keepAwakeEnabled && runtime.remainingSeconds != null
            if (minutes == 0) {
                KeepAwakeController.activate(getApplication(), minutes = 0)
            } else if (isTimedActive) {
                KeepAwakeController.addMinutes(getApplication(), minutes)
            } else {
                KeepAwakeController.activate(getApplication(), minutes)
            }
        }
    }

    override fun onCleared() {
        testJob?.cancel()
        super.onCleared()
    }
}
