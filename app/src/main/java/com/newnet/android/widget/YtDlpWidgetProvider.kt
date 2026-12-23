package com.newnet.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.newnet.android.MainActivity
import com.newnet.android.NewNetApplication
import com.newnet.android.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class YtDlpWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refreshAll(context)
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, YtDlpWidgetProvider::class.java))
            if (ids.isEmpty()) return

            scope.launch {
                val app = appContext as? NewNetApplication ?: return@launch
                val items = runCatching { app.database.downloadDao().observeAll().first() }.getOrDefault(emptyList())
                val active = items.firstOrNull { it.status == "RUNNING" || it.status == "QUEUED" }

                val views = RemoteViews(appContext.packageName, R.layout.widget_ytdlp)
                if (active != null) {
                    val pct = (active.progress * 100).toInt().coerceIn(0, 100)
                    views.setTextViewText(R.id.tv_dl_title, active.title)
                    views.setTextViewText(
                        R.id.tv_dl_subtitle,
                        active.speedText.ifBlank { if (pct > 0) "Downloading · $pct%" else "Preparing…" },
                    )
                    views.setViewVisibility(R.id.pb_dl, View.VISIBLE)
                    views.setProgressBar(R.id.pb_dl, 100, pct, pct <= 0)
                } else {
                    views.setTextViewText(R.id.tv_dl_title, "Paste link to download")
                    views.setTextViewText(R.id.tv_dl_subtitle, "yt-dlp")
                    views.setViewVisibility(R.id.pb_dl, View.GONE)
                }

                val openDownloadsPi = PendingIntent.getActivity(
                    appContext,
                    400,
                    Intent(appContext, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_OPEN_TAB, "downloads")
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val pasteAndDownloadPi = PendingIntent.getActivity(
                    appContext,
                    401,
                    Intent(appContext, MainActivity::class.java).apply {
                        putExtra(MainActivity.EXTRA_PASTE_DOWNLOAD, true)
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                views.setOnClickPendingIntent(R.id.btn_open_downloads, openDownloadsPi)
                views.setOnClickPendingIntent(R.id.btn_paste_download, pasteAndDownloadPi)

                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }
    }
}
