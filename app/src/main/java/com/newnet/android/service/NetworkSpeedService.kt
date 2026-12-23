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
import com.newnet.android.core.network.SpeedFormatter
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
 * Optional persistent notification displaying live download/upload speed using TrafficStats.
 * Automatically pauses sampling while the screen is off to protect battery life.
 */
class NetworkSpeedService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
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
                    startSampling()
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
        if (intent?.action == ACTION_STOP) {
            val app = application as NewNetApplication
            scope.launch {
                app.settingsStore.setLiveSpeedEnabled(false)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val initial = buildNotification("↓ 0 B/s  ·  ↑ 0 B/s")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, initial)
        }
        _trafficState.value = LiveTrafficState(isRunning = true)
        if (isScreenInteractive) startSampling()
        return START_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        runCatching { unregisterReceiver(screenReceiver) }
        _trafficState.value = LiveTrafficState(isRunning = false)
        scope.cancel()
        super.onDestroy()
    }

    private fun startSampling() {
        if (monitorJob?.isActive == true) return
        monitorJob = scope.launch {
            var lastRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            var lastTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            var lastTimeMs = System.currentTimeMillis()

            while (isActive && isScreenInteractive) {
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
                notificationManager.notify(NOTIFICATION_ID, buildNotification(text))
            }
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, NetworkSpeedService::class.java).apply { action = ACTION_STOP },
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
        private const val NOTIFICATION_ID = 4200
        private const val SAMPLE_INTERVAL_MS = 2_000L

        private val _trafficState = MutableStateFlow(LiveTrafficState())
        val trafficState: StateFlow<LiveTrafficState> = _trafficState.asStateFlow()
    }
}
