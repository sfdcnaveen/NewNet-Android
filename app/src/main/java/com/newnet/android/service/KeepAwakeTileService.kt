package com.newnet.android.service

import android.content.Context
import android.os.PowerManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.newnet.android.NewNetApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Quick Settings tile for Keep Awake. Uses a bounded screen-bright wake lock
 * only while toggled active, paired with FLAG_KEEP_SCREEN_ON inside the app.
 */
class KeepAwakeTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        scope.launch {
            val enabled = (application as NewNetApplication).settingsStore.settings.first().keepAwakeEnabled
            updateTile(enabled)
        }
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val settingsStore = (application as NewNetApplication).settingsStore
            val next = !settingsStore.settings.first().keepAwakeEnabled
            settingsStore.setKeepAwakeEnabled(next)
            KeepAwakeController.setEnabled(applicationContext, next)
            updateTile(next)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun updateTile(enabled: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Keep Awake"
        tile.updateTile()
    }
}

object KeepAwakeController {
    @Suppress("DEPRECATION")
    private var wakeLock: PowerManager.WakeLock? = null

    @Suppress("DEPRECATION")
    fun setEnabled(context: Context, enabled: Boolean) {
        if (enabled) {
            if (wakeLock?.isHeld == true) return
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE,
                "NewNet:KeepAwake",
            ).apply {
                setReferenceCounted(false)
                // Safety timeout: 4 hours max to avoid draining battery if forgotten.
                acquire(4 * 60 * 60 * 1000L)
            }
        } else {
            runCatching {
                if (wakeLock?.isHeld == true) wakeLock?.release()
            }
            wakeLock = null
        }
    }
}
