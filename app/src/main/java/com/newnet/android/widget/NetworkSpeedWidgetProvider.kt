package com.newnet.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.newnet.android.MainActivity
import com.newnet.android.NewNetApplication
import com.newnet.android.R
import com.newnet.android.core.network.SpeedFormatter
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
        if (intent.action == ACTION_TOGGLE_LIVE) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            scope.launch {
                val app = context.applicationContext as NewNetApplication
                val next = !app.settingsStore.settings.first().liveSpeedEnabled
                app.settingsStore.setLiveSpeedEnabled(next)
                val svcIntent = Intent(app, NetworkSpeedService::class.java).apply {
                    action = if (next) NetworkSpeedService.ACTION_START else NetworkSpeedService.ACTION_STOP
                }
                runCatching {
                    if (next) ContextCompat.startForegroundService(app, svcIntent)
                    else app.startService(svcIntent)
                }
                refreshAll(app)
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_LIVE = "com.newnet.android.widget.NETWORK_TOGGLE_LIVE"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, NetworkSpeedWidgetProvider::class.java))
            if (ids.isEmpty()) return

            scope.launch {
                val app = appContext as? NewNetApplication ?: return@launch
                val settings = app.settingsStore.settings.first()
                val live = NetworkSpeedService.trafficState.value
                val views = RemoteViews(appContext.packageName, R.layout.widget_network_speed)

                if (live.isRunning) {
                    views.setTextViewText(R.id.tv_down, SpeedFormatter.formatBytesPerSec(live.downloadBytesPerSec))
                    views.setTextViewText(R.id.tv_up, SpeedFormatter.formatBytesPerSec(live.uploadBytesPerSec))
                    views.setTextViewText(R.id.tv_down_label, "Live ↓")
                    views.setTextViewText(R.id.tv_up_label, "Live ↑")
                } else {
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
                }
                views.setTextViewText(
                    R.id.tv_ping,
                    if (settings.lastSpeedPingMs > 0) "${settings.lastSpeedPingMs}ms" else "--",
                )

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

                val openTestPi = PendingIntent.getActivity(
                    appContext,
                    301,
                    Intent(appContext, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_OPEN_TAB, "network")
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setOnClickPendingIntent(R.id.btn_speed_test, openTestPi)
                views.setOnClickPendingIntent(R.id.widget_root, openTestPi)

                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }
    }
}
