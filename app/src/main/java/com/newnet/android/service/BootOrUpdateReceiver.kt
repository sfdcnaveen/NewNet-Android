package com.newnet.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.newnet.android.NewNetApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restarts the optional Live Speed foreground service after app updates/reinstalls
 * or device reboots when the user has Live Speed enabled.
 */
class BootOrUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as NewNetApplication
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val enabled = app.settingsStore.settings.first().liveSpeedEnabled
                if (enabled) {
                    val startIntent = Intent(context, NetworkSpeedService::class.java).apply {
                        this.action = NetworkSpeedService.ACTION_START
                    }
                    runCatching {
                        ContextCompat.startForegroundService(context, startIntent)
                    }
                }
                com.newnet.android.widget.KeepAwakeWidgetHelper.refreshAll(app)
                com.newnet.android.widget.NetworkSpeedWidgetProvider.refreshAll(app)
                com.newnet.android.widget.YtDlpWidgetProvider.refreshAll(app)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
