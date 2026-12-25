package com.newnet.android.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.TrafficStats
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.newnet.android.MainActivity
import com.newnet.android.NewNetApplication
import com.newnet.android.R
import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.core.network.SpeedFormatter
import com.newnet.android.core.network.SpeedTestHistoryEntry
import com.newnet.android.data.network.SpeedTestClient
import com.newnet.android.data.network.SpeedTestPhase
import com.newnet.android.data.network.SpeedTestResult
import com.newnet.android.widget.NetworkSpeedWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LiveTrafficState(
    val downloadBytesPerSec: Double = 0.0,
    val uploadBytesPerSec: Double = 0.0,
    val isRunning: Boolean = false,
)

/**
 * Optional persistent notification displaying live download/upload speed using TrafficStats,
 * and background runner for one-tap home screen widget speed tests (without opening the app).
 * Automatically pauses TrafficStats sampling while the screen is off to protect battery life.
 */
class NetworkSpeedService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var speedTestJob: Job? = null
    private var isLiveSpeedActive = false
    private var isForeground = false
    private var isScreenInteractive = true

    private val notificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    monitorJob?.cancel()
                    monitorJob = null
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenInteractive = true
                    if (isLiveSpeedActive) startSampling()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = pm?.isInteractive ?: true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as NewNetApplication
        when (intent?.action) {
            ACTION_STOP -> {
                isLiveSpeedActive = false
                monitorJob?.cancel()
                monitorJob = null
                _trafficState.value = LiveTrafficState(isRunning = false)
                scope.launch {
                    app.settingsStore.setLiveSpeedEnabled(false)
                }
                NetworkSpeedWidgetProvider.refreshAll(applicationContext)
                stopIfIdle()
                return START_NOT_STICKY
            }
            ACTION_RUN_SPEED_TEST -> {
                ensureForeground(
                    text = "Starting speed test…",
                    isSpeedTestOnly = !isLiveSpeedActive,
                )
                startWidgetSpeedTest(app)
                return if (isLiveSpeedActive) START_STICKY else START_NOT_STICKY
            }
            ACTION_CANCEL_SPEED_TEST -> {
                speedTestJob?.cancel()
                speedTestJob = null
                _speedTestState.value = SpeedTestResult(phase = SpeedTestPhase.IDLE)
                NetworkSpeedWidgetProvider.refreshAll(applicationContext)
                stopIfIdle()
                return if (isLiveSpeedActive) START_STICKY else START_NOT_STICKY
            }
            else -> {
                isLiveSpeedActive = true
                ensureForeground(
                    text = "↓ 0 B/s  ·  ↑ 0 B/s",
                    isSpeedTestOnly = false,
                )
                _trafficState.value = LiveTrafficState(isRunning = true)
                if (isScreenInteractive) startSampling()
                NetworkSpeedWidgetProvider.refreshAll(applicationContext)
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        speedTestJob?.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        _trafficState.value = LiveTrafficState(isRunning = false)
        if (isSpeedTestRunning(_speedTestState.value.phase)) {
            _speedTestState.value = SpeedTestResult(phase = SpeedTestPhase.IDLE)
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureForeground(text: String, isSpeedTestOnly: Boolean) {
        val notification = buildNotification(text, isSpeedTestOnly)
        if (!isForeground) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForeground = true
        } else {
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun stopIfIdle() {
        if (!isLiveSpeedActive && speedTestJob?.isActive != true) {
            isForeground = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startWidgetSpeedTest(app: NewNetApplication) {
        if (speedTestJob?.isActive == true) return

        val job = scope.launch {
            try {
                if (!app.connectivityMonitor.checkCurrentlyOnline()) {
                    _speedTestState.value = SpeedTestResult(
                        phase = SpeedTestPhase.ERROR,
                        errorMessage = "No internet",
                    )
                    NetworkSpeedWidgetProvider.refreshAll(applicationContext)
                    return@launch
                }

                var lastPhase: SpeedTestPhase? = null
                var lastWidgetUpdateMs = 0L
                val client = SpeedTestClient()

                client.runTest { update ->
                    val normalized = if (update.phase == SpeedTestPhase.ERROR) {
                        update.copy(errorMessage = FriendlyNetworkError.fromMessage(update.errorMessage))
                    } else {
                        update
                    }
                    _speedTestState.value = normalized

                    val now = System.currentTimeMillis()
                    val phaseChanged = normalized.phase != lastPhase
                    val isTerminal = normalized.phase == SpeedTestPhase.DONE ||
                        normalized.phase == SpeedTestPhase.ERROR ||
                        normalized.phase == SpeedTestPhase.IDLE

                    if (phaseChanged || isTerminal || now - lastWidgetUpdateMs >= WIDGET_UPDATE_INTERVAL_MS) {
                        lastPhase = normalized.phase
                        lastWidgetUpdateMs = now
                        NetworkSpeedWidgetProvider.refreshAll(applicationContext)
                        if (!isLiveSpeedActive && !isTerminal) {
                            notificationManager.notify(
                                NOTIFICATION_ID,
                                buildNotification(formatSpeedTestNotification(normalized), isSpeedTestOnly = true),
                            )
                        }
                    }

                    if (normalized.phase == SpeedTestPhase.DONE) {
                        scope.launch {
                            app.settingsStore.setLastSpeedTest(
                                pingMs = normalized.pingMs.toInt(),
                                downloadMbps = normalized.downloadMbps,
                                uploadMbps = normalized.uploadMbps,
                            )
                            app.settingsStore.recordSpeedTestHistory(
                                SpeedTestHistoryEntry(
                                    timestampEpochMs = System.currentTimeMillis(),
                                    pingMs = normalized.pingMs,
                                    jitterMs = normalized.jitterMs,
                                    loadedDownloadPingMs = normalized.loadedDownloadPingMs,
                                    loadedUploadPingMs = normalized.loadedUploadPingMs,
                                    downloadMbps = normalized.downloadMbps,
                                    uploadMbps = normalized.uploadMbps,
                                ),
                            )
                            NetworkSpeedWidgetProvider.refreshAll(applicationContext)
                        }
                    }
                }
            } catch (_: CancellationException) {
                _speedTestState.value = SpeedTestResult(phase = SpeedTestPhase.IDLE)
                NetworkSpeedWidgetProvider.refreshAll(applicationContext)
            } catch (t: Throwable) {
                _speedTestState.value = SpeedTestResult(
                    phase = SpeedTestPhase.ERROR,
                    errorMessage = FriendlyNetworkError.from(t),
                )
                NetworkSpeedWidgetProvider.refreshAll(applicationContext)
            } finally {
                if (speedTestJob === coroutineContext[Job]) {
                    speedTestJob = null
                }
                if (isLiveSpeedActive) {
                    val live = _trafficState.value
                    val text = "↓ ${SpeedFormatter.formatBytesPerSec(live.downloadBytesPerSec)}  ·  ↑ ${SpeedFormatter.formatBytesPerSec(live.uploadBytesPerSec)}"
                    notificationManager.notify(NOTIFICATION_ID, buildNotification(text, isSpeedTestOnly = false))
                }
                stopIfIdle()
            }
        }
        speedTestJob = job
    }

    private fun formatSpeedTestNotification(result: SpeedTestResult): String {
        return when (result.phase) {
            SpeedTestPhase.PING -> "Speed test · Measuring ping…"
            SpeedTestPhase.DOWNLOAD -> "Speed test · ↓ ${SpeedFormatter.formatMbps(result.liveMbps)} Mbps"
            SpeedTestPhase.UPLOAD -> "Speed test · ↑ ${SpeedFormatter.formatMbps(result.liveMbps)} Mbps"
            else -> "Running speed test…"
        }
    }

    private fun startSampling() {
        if (monitorJob?.isActive == true) return
        monitorJob = scope.launch {
            var lastRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var lastTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            var lastTimeMs = System.currentTimeMillis()

            while (isActive && isScreenInteractive && isLiveSpeedActive) {
                delay(SAMPLE_INTERVAL_MS)
                val nowMs = System.currentTimeMillis()
                val elapsedSec = ((nowMs - lastTimeMs) / 1000.0).coerceAtLeast(0.5)
                val rx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
                val tx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)

                val downRate = ((rx - lastRx).coerceAtLeast(0L)) / elapsedSec
                val upRate = ((tx - lastTx).coerceAtLeast(0L)) / elapsedSec

                lastRx = rx
                lastTx = tx
                lastTimeMs = nowMs

                _trafficState.value = LiveTrafficState(
                    downloadBytesPerSec = downRate,
                    uploadBytesPerSec = upRate,
                    isRunning = true,
                )

                val text = "↓ ${SpeedFormatter.formatBytesPerSec(downRate)}  ·  ↑ ${SpeedFormatter.formatBytesPerSec(upRate)}"
                notificationManager.notify(NOTIFICATION_ID, buildNotification(text, isSpeedTestOnly = false))
            }
        }
    }

    private fun buildNotification(text: String, isSpeedTestOnly: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_OPEN_TAB, "network")
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopAction = if (isSpeedTestOnly) ACTION_CANCEL_SPEED_TEST else ACTION_STOP
        val stopIntent = PendingIntent.getService(
            this,
            if (isSpeedTestOnly) 2 else 1,
            Intent(this, NetworkSpeedService::class.java).apply { action = stopAction },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, NewNetApplication.CHANNEL_NETWORK_SPEED)
            .setSmallIcon(R.drawable.ic_stat_speed)
            .setContentTitle(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.newnet.android.action.START_SPEED"
        const val ACTION_STOP = "com.newnet.android.action.STOP_SPEED"
        const val ACTION_RUN_SPEED_TEST = "com.newnet.android.action.RUN_SPEED_TEST"
        const val ACTION_CANCEL_SPEED_TEST = "com.newnet.android.action.CANCEL_SPEED_TEST"
        private const val NOTIFICATION_ID = 4200
        private const val SAMPLE_INTERVAL_MS = 2_000L
        private const val WIDGET_UPDATE_INTERVAL_MS = 450L

        private val _trafficState = MutableStateFlow(LiveTrafficState())
        val trafficState: StateFlow<LiveTrafficState> = _trafficState.asStateFlow()

        private val _speedTestState = MutableStateFlow(SpeedTestResult())
        val speedTestState: StateFlow<SpeedTestResult> = _speedTestState.asStateFlow()

        fun isSpeedTestRunning(phase: SpeedTestPhase = _speedTestState.value.phase): Boolean =
            phase == SpeedTestPhase.PING ||
                phase == SpeedTestPhase.DOWNLOAD ||
                phase == SpeedTestPhase.UPLOAD

        fun resetSpeedTestIdle() {
            _speedTestState.value = SpeedTestResult(phase = SpeedTestPhase.IDLE)
        }
    }
}
