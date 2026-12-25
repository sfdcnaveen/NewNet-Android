package com.newnet.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.newnet.android.NewNetApplication
import com.newnet.android.R
import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.core.network.SpeedFormatter
import com.newnet.android.data.network.SpeedTestPhase
import com.newnet.android.service.NetworkSpeedService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NetworkSpeedWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val app = context.applicationContext as? NewNetApplication ?: return
        when (intent.action) {
            ACTION_TOGGLE_LIVE -> {
                val pending = goAsync()
                scope.launch {
                    try {
                        val next = !app.settingsStore.settings.first().liveSpeedEnabled
                        app.settingsStore.setLiveSpeedEnabled(next)
                        val svcIntent = Intent(app, NetworkSpeedService::class.java).apply {
                            action = if (next) NetworkSpeedService.ACTION_START else NetworkSpeedService.ACTION_STOP
                        }
                        runCatching {
                            if (next) ContextCompat.startForegroundService(app, svcIntent)
                            else app.startService(svcIntent)
                        }
                        if (!next && NetworkSpeedService.speedTestState.value.phase == SpeedTestPhase.DONE) {
                            NetworkSpeedService.resetSpeedTestIdle()
                        }
                        refreshAll(app)
                    } finally {
                        pending.finish()
                    }
                }
            }
            ACTION_RUN_SPEED_TEST -> {
                if (!app.connectivityMonitor.checkCurrentlyOnline()) {
                    refreshAll(app, overrideTitle = "No internet")
                    return
                }
                val svcIntent = Intent(app, NetworkSpeedService::class.java).apply {
                    action = NetworkSpeedService.ACTION_RUN_SPEED_TEST
                }
                val started = runCatching {
                    ContextCompat.startForegroundService(app, svcIntent)
                }.isSuccess
                if (!started) {
                    refreshAll(app, overrideTitle = "Open app to test")
                } else {
                    refreshAll(app)
                }
            }
            ACTION_CANCEL_SPEED_TEST -> {
                if (NetworkSpeedService.isSpeedTestRunning()) {
                    val svcIntent = Intent(app, NetworkSpeedService::class.java).apply {
                        action = NetworkSpeedService.ACTION_CANCEL_SPEED_TEST
                    }
                    runCatching { app.startService(svcIntent) }
                } else {
                    NetworkSpeedService.resetSpeedTestIdle()
                    refreshAll(app)
                }
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_LIVE = "com.newnet.android.widget.NETWORK_TOGGLE_LIVE"
        const val ACTION_RUN_SPEED_TEST = "com.newnet.android.widget.NETWORK_RUN_SPEED_TEST"
        const val ACTION_CANCEL_SPEED_TEST = "com.newnet.android.widget.NETWORK_CANCEL_SPEED_TEST"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun refreshAll(context: Context, overrideTitle: String? = null) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, NetworkSpeedWidgetProvider::class.java))
            if (ids.isEmpty()) return

            scope.launch {
                val app = appContext as? NewNetApplication ?: return@launch
                val settings = app.settingsStore.settings.first()
                val live = NetworkSpeedService.trafficState.value
                val test = NetworkSpeedService.speedTestState.value
                val isTesting = NetworkSpeedService.isSpeedTestRunning(test.phase)
                val views = RemoteViews(appContext.packageName, R.layout.widget_network_speed)

                val titleText = overrideTitle ?: when (test.phase) {
                    SpeedTestPhase.PING -> "Measuring ping…"
                    SpeedTestPhase.DOWNLOAD -> "Downloading…"
                    SpeedTestPhase.UPLOAD -> "Uploading…"
                    SpeedTestPhase.ERROR -> FriendlyNetworkError.fromMessage(test.errorMessage)
                    else -> "Internet Speed"
                }
                views.setTextViewText(R.id.tv_title, titleText)

                if (isTesting) {
                    views.setViewVisibility(R.id.pb_speed_test, View.VISIBLE)
                    views.setProgressBar(
                        R.id.pb_speed_test,
                        100,
                        (test.progress * 100f).toInt().coerceIn(0, 100),
                        test.phase == SpeedTestPhase.PING,
                    )
                } else {
                    views.setViewVisibility(R.id.pb_speed_test, View.GONE)
                }

                when {
                    isTesting -> {
                        val downText = when (test.phase) {
                            SpeedTestPhase.DOWNLOAD -> SpeedFormatter.formatMbps(test.liveMbps)
                            SpeedTestPhase.UPLOAD -> SpeedFormatter.formatMbps(test.downloadMbps)
                            else -> "--"
                        }
                        val upText = if (test.phase == SpeedTestPhase.UPLOAD) {
                            SpeedFormatter.formatMbps(test.liveMbps)
                        } else {
                            "--"
                        }
                        val pingText = if (test.pingMs > 0L) "${test.pingMs}ms" else "…"
                        views.setTextViewText(R.id.tv_down, downText)
                        views.setTextViewText(R.id.tv_up, upText)
                        views.setTextViewText(R.id.tv_ping, pingText)
                        views.setTextViewText(R.id.tv_down_label, "Mbps ↓")
                        views.setTextViewText(R.id.tv_up_label, "Mbps ↑")
                    }
                    test.phase == SpeedTestPhase.DONE -> {
                        views.setTextViewText(R.id.tv_down, SpeedFormatter.formatMbps(test.downloadMbps))
                        views.setTextViewText(R.id.tv_up, SpeedFormatter.formatMbps(test.uploadMbps))
                        views.setTextViewText(R.id.tv_ping, if (test.pingMs > 0L) "${test.pingMs}ms" else "--")
                        views.setTextViewText(R.id.tv_down_label, "Mbps ↓")
                        views.setTextViewText(R.id.tv_up_label, "Mbps ↑")
                    }
                    live.isRunning -> {
                        views.setTextViewText(R.id.tv_down, SpeedFormatter.formatBytesPerSec(live.downloadBytesPerSec))
                        views.setTextViewText(R.id.tv_up, SpeedFormatter.formatBytesPerSec(live.uploadBytesPerSec))
                        views.setTextViewText(R.id.tv_down_label, "Live ↓")
                        views.setTextViewText(R.id.tv_up_label, "Live ↑")
                        views.setTextViewText(
                            R.id.tv_ping,
                            if (settings.lastSpeedPingMs > 0) "${settings.lastSpeedPingMs}ms" else "--",
                        )
                    }
                    else -> {
                        views.setTextViewText(
                            R.id.tv_down,
                            if (settings.lastSpeedDownMbps > 0.0) SpeedFormatter.formatMbps(settings.lastSpeedDownMbps) else "--",
                        )
                        views.setTextViewText(
                            R.id.tv_up,
                            if (settings.lastSpeedUpMbps > 0.0) SpeedFormatter.formatMbps(settings.lastSpeedUpMbps) else "--",
                        )
                        views.setTextViewText(R.id.tv_down_label, if (settings.lastSpeedDownMbps > 0.0) "Mbps ↓" else "Down")
                        views.setTextViewText(R.id.tv_up_label, if (settings.lastSpeedUpMbps > 0.0) "Mbps ↑" else "Up")
                        views.setTextViewText(
                            R.id.tv_ping,
                            if (settings.lastSpeedPingMs > 0) "${settings.lastSpeedPingMs}ms" else "--",
                        )
                    }
                }

                val liveOn = settings.liveSpeedEnabled || live.isRunning
                views.setTextViewText(R.id.btn_live, if (liveOn) "Live On" else "Live")
                views.setInt(
                    R.id.btn_live,
                    "setBackgroundResource",
                    if (liveOn) R.drawable.widget_pill_primary else R.drawable.widget_pill_tonal,
                )
                views.setTextColor(
                    R.id.btn_live,
                    ContextCompat.getColor(
                        appContext,
                        if (liveOn) R.color.widget_on_primary else R.color.widget_on_surface,
                    ),
                )

                val liveTogglePi = PendingIntent.getBroadcast(
                    appContext,
                    300,
                    Intent(appContext, NetworkSpeedWidgetProvider::class.java).apply { action = ACTION_TOGGLE_LIVE },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setOnClickPendingIntent(R.id.btn_live, liveTogglePi)

                // Run / cancel the speed test directly in the background without opening the app.
                val testAction = if (isTesting) ACTION_CANCEL_SPEED_TEST else ACTION_RUN_SPEED_TEST
                val testButtonPi = PendingIntent.getBroadcast(
                    appContext,
                    if (isTesting) 302 else 301,
                    Intent(appContext, NetworkSpeedWidgetProvider::class.java).apply { action = testAction },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setTextViewText(R.id.btn_speed_test, if (isTesting) "Stop" else "Speed Test")
                views.setInt(
                    R.id.btn_speed_test,
                    "setBackgroundResource",
                    if (isTesting) R.drawable.widget_pill_tonal else R.drawable.widget_pill_primary,
                )
                views.setTextColor(
                    R.id.btn_speed_test,
                    ContextCompat.getColor(
                        appContext,
                        if (isTesting) R.color.widget_on_surface else R.color.widget_on_primary,
                    ),
                )
                views.setOnClickPendingIntent(R.id.btn_speed_test, testButtonPi)

                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }
    }
}
