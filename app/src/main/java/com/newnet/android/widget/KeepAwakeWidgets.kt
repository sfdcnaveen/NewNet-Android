package com.newnet.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.newnet.android.NewNetApplication
import com.newnet.android.R
import com.newnet.android.core.network.KeepAwakeTimer
import com.newnet.android.service.KeepAwakeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Shared action & RemoteViews rendering helpers for both Keep Awake widget sizes.
 */
object KeepAwakeWidgetHelper {
    const val ACTION_TOGGLE = "com.newnet.android.widget.KEEP_AWAKE_TOGGLE"
    const val ACTION_PRESET = "com.newnet.android.widget.KEEP_AWAKE_PRESET"
    const val EXTRA_MINUTES = "minutes"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun handleAction(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TOGGLE -> {
                scope.launch {
                    val app = context.applicationContext as NewNetApplication
                    val settings = app.settingsStore.settings.first()
                    if (settings.keepAwakeEnabled) {
                        KeepAwakeController.deactivate(app)
                    } else {
                        KeepAwakeController.activate(app, settings.keepAwakeDurationMinutes)
                    }
                    refreshAll(app)
                }
            }
            ACTION_PRESET -> {
                val mins = intent.getIntExtra(EXTRA_MINUTES, 0)
                scope.launch {
                    val app = context.applicationContext as NewNetApplication
                    val settings = app.settingsStore.settings.first()
                    val isTimedActive = settings.keepAwakeEnabled && settings.keepAwakeEndEpochMs > System.currentTimeMillis()
                    if (mins == 0) {
                        KeepAwakeController.activate(app, 0)
                    } else if (isTimedActive) {
                        KeepAwakeController.addMinutes(app, mins)
                    } else {
                        KeepAwakeController.activate(app, mins)
                    }
                    refreshAll(app)
                }
            }
        }
    }

    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        scope.launch {
            val app = appContext as? NewNetApplication ?: return@launch
            val settings = app.settingsStore.settings.first()
            val now = System.currentTimeMillis()
            val isActive = settings.keepAwakeEnabled && (settings.keepAwakeEndEpochMs == 0L || settings.keepAwakeEndEpochMs > now)
            val endMs = if (isActive) settings.keepAwakeEndEpochMs else 0L

            val compactIds = manager.getAppWidgetIds(ComponentName(appContext, KeepAwakeCompactWidgetProvider::class.java))
            compactIds.forEach { id ->
                manager.updateAppWidget(id, buildCompactViews(appContext, isActive, endMs))
            }

            val timerIds = manager.getAppWidgetIds(ComponentName(appContext, KeepAwakeTimersWidgetProvider::class.java))
            timerIds.forEach { id ->
                manager.updateAppWidget(id, buildTimersViews(appContext, isActive, endMs))
            }
        }
    }

    private fun buildCompactViews(context: Context, isActive: Boolean, endEpochMs: Long): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_keep_awake_compact)
        applyCommonState(context, views, isActive, endEpochMs)
        views.setOnClickPendingIntent(R.id.widget_root, togglePendingIntent(context, KeepAwakeCompactWidgetProvider::class.java, 100))
        return views
    }

    private fun buildTimersViews(context: Context, isActive: Boolean, endEpochMs: Long): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_keep_awake_timers)
        applyCommonState(context, views, isActive, endEpochMs)
        val isTimed = isActive && endEpochMs > System.currentTimeMillis()

        views.setTextViewText(R.id.btn_toggle, if (isActive) "Stop" else "Start")
        views.setOnClickPendingIntent(R.id.btn_toggle, togglePendingIntent(context, KeepAwakeTimersWidgetProvider::class.java, 200))

        val buttons = listOf(
            R.id.btn_inf to 0,
            R.id.btn_15m to 15,
            R.id.btn_30m to 30,
            R.id.btn_1h to 60,
            R.id.btn_2h to 120,
        )
        buttons.forEachIndexed { idx, (viewId, mins) ->
            views.setTextViewText(viewId, KeepAwakeTimer.presetLabel(mins, isTimed))
            val isInfSelected = isActive && endEpochMs == 0L && mins == 0
            views.setInt(
                viewId,
                "setBackgroundResource",
                if (isInfSelected) R.drawable.widget_pill_primary else R.drawable.widget_pill_tonal,
            )
            views.setTextColor(
                viewId,
                ContextCompat.getColor(
                    context,
                    if (isInfSelected) R.color.widget_on_primary else R.color.widget_on_surface,
                ),
            )
            views.setOnClickPendingIntent(viewId, presetPendingIntent(context, mins, 210 + idx))
        }
        return views
    }

    private fun applyCommonState(context: Context, views: RemoteViews, isActive: Boolean, endEpochMs: Long) {
        val bgRes = if (isActive) R.drawable.widget_bg_active else R.drawable.widget_bg_surface
        val fgColor = ContextCompat.getColor(
            context,
            if (isActive) R.color.widget_on_primary_container else R.color.widget_on_surface,
        )
        val subColor = ContextCompat.getColor(
            context,
            if (isActive) R.color.widget_on_primary_container else R.color.widget_on_surface_variant,
        )
        views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
        views.setTextColor(R.id.widget_title, fgColor)
        views.setInt(R.id.widget_icon, "setColorFilter", fgColor)

        val now = System.currentTimeMillis()
        if (isActive && endEpochMs > now) {
            val base = SystemClock.elapsedRealtime() + (endEpochMs - now)
            views.setViewVisibility(R.id.widget_status, View.GONE)
            views.setViewVisibility(R.id.widget_countdown, View.VISIBLE)
            views.setChronometerCountDown(R.id.widget_countdown, true)
            views.setChronometer(R.id.widget_countdown, base, null, true)
            views.setTextColor(R.id.widget_countdown, fgColor)
        } else {
            views.setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime(), null, false)
            views.setViewVisibility(R.id.widget_countdown, View.GONE)
            views.setViewVisibility(R.id.widget_status, View.VISIBLE)
            views.setTextViewText(R.id.widget_status, if (isActive) "Indefinite" else "Off")
            views.setTextColor(R.id.widget_status, subColor)
        }
    }

    private fun togglePendingIntent(context: Context, cls: Class<*>, reqCode: Int): PendingIntent {
        val intent = Intent(context, cls).apply { action = ACTION_TOGGLE }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun presetPendingIntent(context: Context, minutes: Int, reqCode: Int): PendingIntent {
        val intent = Intent(context, KeepAwakeTimersWidgetProvider::class.java).apply {
            action = ACTION_PRESET
            putExtra(EXTRA_MINUTES, minutes)
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

class KeepAwakeCompactWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        KeepAwakeWidgetHelper.refreshAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == KeepAwakeWidgetHelper.ACTION_TOGGLE) {
            KeepAwakeWidgetHelper.handleAction(context, intent)
        }
    }
}

class KeepAwakeTimersWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        KeepAwakeWidgetHelper.refreshAll(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == KeepAwakeWidgetHelper.ACTION_TOGGLE ||
            intent.action == KeepAwakeWidgetHelper.ACTION_PRESET
        ) {
            KeepAwakeWidgetHelper.handleAction(context, intent)
        }
    }
}
