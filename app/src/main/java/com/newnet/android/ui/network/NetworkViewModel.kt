package com.newnet.android.ui.network

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.NewNetApplication
import com.newnet.android.data.network.SpeedTestClient
import com.newnet.android.data.network.SpeedTestPhase
import com.newnet.android.data.network.SpeedTestResult
import com.newnet.android.service.KeepAwakeController
import com.newnet.android.service.KeepAwakeRuntimeState
import com.newnet.android.service.LiveTrafficState
import com.newnet.android.service.NetworkSpeedService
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
)

class NetworkViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NewNetApplication
    private val speedTestClient = SpeedTestClient()
    private val speedTestState = MutableStateFlow(SpeedTestResult())
    private var testJob: Job? = null

    val uiState: StateFlow<NetworkUiState> = combine(
        speedTestState,
        NetworkSpeedService.trafficState,
        KeepAwakeController.runtimeState,
        app.settingsStore.settings,
    ) { test, traffic, awakeRuntime, settings ->
        NetworkUiState(
            speedTest = test,
            liveTraffic = traffic,
            liveSpeedEnabled = settings.liveSpeedEnabled || traffic.isRunning,
            keepAwakeEnabled = settings.keepAwakeEnabled || awakeRuntime.isActive,
            keepAwakeRuntime = awakeRuntime,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NetworkUiState(),
    )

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

        testJob = viewModelScope.launch {
            speedTestClient.runTest { update ->
                speedTestState.value = update
                if (update.phase == SpeedTestPhase.DONE) {
                    viewModelScope.launch {
                        app.settingsStore.setLastSpeedTest(
                            pingMs = update.pingMs.toInt(),
                            downloadMbps = update.downloadMbps,
                            uploadMbps = update.uploadMbps,
                        )
                        com.newnet.android.widget.NetworkSpeedWidgetProvider.refreshAll(app)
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
