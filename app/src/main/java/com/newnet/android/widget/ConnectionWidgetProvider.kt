package com.newnet.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.newnet.android.MainActivity
import com.newnet.android.NewNetApplication
import com.newnet.android.R
import com.newnet.android.core.network.ConnectionInfoFormatter
import com.newnet.android.data.network.ConnectionInfoProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ConnectionWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            refreshAll(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.newnet.android.widget.CONNECTION_REFRESH"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, ConnectionWidgetProvider::class.java))
            if (ids.isEmpty()) return

            scope.launch {
                val app = appContext as? NewNetApplication ?: return@launch
                val provider = ConnectionInfoProvider(appContext)
                val info = provider.snapshotLocal()
                val settings = app.settingsStore.settings.first()
                val views = RemoteViews(appContext.packageName, R.layout.widget_connection)

                val badge = buildString {
                    append(info.transport)
                    ConnectionInfoFormatter.formatWifiStandard(info.wifiStandard)?.let { append(" · $it") }
                    if (info.isCaptivePortal) append(" · Portal")
                }
                views.setTextViewText(R.id.tv_conn_title, badge)

                val linkText = when {
                    info.linkSpeedMbps != null -> {
                        val band = ConnectionInfoFormatter.formatFrequencyBand(info.frequencyMhz)
                        if (band != null) "${info.linkSpeedMbps} Mbps · $band" else "${info.linkSpeedMbps} Mbps"
                    }
                    info.isConnected -> if (info.isMetered) "Metered" else "Unmetered"
                    else -> "Offline"
                }
                views.setTextViewText(R.id.tv_conn_subtitle, linkText)
                views.setTextViewText(R.id.tv_conn_local_ip, info.localIpv4 ?: "--")
                views.setTextViewText(
                    R.id.tv_conn_public_ip,
                    settings.lastPublicIp.ifBlank { "--" },
                )
                views.setTextViewText(
                    R.id.tv_conn_signal,
                    info.signalDbm?.let { "$it dBm" } ?: (if (info.isVpnActive) "VPN" else "--"),
                )

                val openPi = PendingIntent.getActivity(
                    appContext,
                    400,
                    Intent(appContext, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_OPEN_TAB, "network")
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setOnClickPendingIntent(R.id.widget_conn_root, openPi)

                val refreshPi = PendingIntent.getBroadcast(
                    appContext,
                    401,
                    Intent(appContext, ConnectionWidgetProvider::class.java).apply { action = ACTION_REFRESH },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setOnClickPendingIntent(R.id.btn_conn_refresh, refreshPi)

                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }
    }
}
