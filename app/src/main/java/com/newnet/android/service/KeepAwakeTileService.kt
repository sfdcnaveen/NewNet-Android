package com.newnet.android.service

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.newnet.android.NewNetApplication
import com.newnet.android.core.network.KeepAwakeTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class KeepAwakeRuntimeState(
    val isActive: Boolean = false,
    val endEpochMs: Long = 0L,
    val remainingSeconds: Int? = null,
)

/**
 * Quick Settings tile for Keep Awake showing live timer countdown when active.
 */
class KeepAwakeTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listenJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listenJob?.cancel()
        listenJob = scope.launch {
            KeepAwakeController.reconcile(applicationContext)
            KeepAwakeController.runtimeState.collectLatest { runtime ->
                updateTile(runtime)
            }
        }
    }

    override fun onStopListening() {
        listenJob?.cancel()
        listenJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        scope.launch {
            val app = application as NewNetApplication
            val settings = app.settingsStore.settings.first()
            if (settings.keepAwakeEnabled) {
                KeepAwakeController.deactivate(applicationContext)
            } else {
                KeepAwakeController.activate(applicationContext, settings.keepAwakeDurationMinutes)
            }
            updateTile(KeepAwakeController.runtimeState.value)
        }
    }

    override fun onDestroy() {
        listenJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun updateTile(runtime: KeepAwakeRuntimeState) {
        val tile = qsTile ?: return
        tile.state = if (runtime.isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = "Keep Awake"
            tile.subtitle = if (runtime.isActive) {
                KeepAwakeTimer.formatRemaining(runtime.remainingSeconds)
            } else {
                "Off"
            }
        } else {
            tile.label = if (runtime.isActive && runtime.remainingSeconds != null) {
                "Awake · ${KeepAwakeTimer.formatRemaining(runtime.remainingSeconds)}"
            } else {
                "Keep Awake"
            }
        }
        tile.updateTile()
    }
}

/**
 * Shared Keep Awake controller managing WakeLock, macOS-NewNet-compatible timers,
 * additive duration extensions, auto-disable on screen lock, and QS tile sync.
 */
object KeepAwakeController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _runtimeState = MutableStateFlow(KeepAwakeRuntimeState())
    val runtimeState: StateFlow<KeepAwakeRuntimeState> = _runtimeState.asStateFlow()

    @Suppress("DEPRECATION")
    private var wakeLock: PowerManager.WakeLock? = null
    private var tickerJob: Job? = null
    private var lockReceiver: BroadcastReceiver? = null
    private var lockReceiverContext: Context? = null

    suspend fun reconcile(context: Context) {
        val app = context.applicationContext as? NewNetApplication ?: return
        val settings = app.settingsStore.settings.first()
        if (!settings.keepAwakeEnabled) {
            releaseResources()
            _runtimeState.value = KeepAwakeRuntimeState()
            return
        }
        val now = System.currentTimeMillis()
        if (settings.keepAwakeEndEpochMs > 0L && settings.keepAwakeEndEpochMs <= now) {
            deactivate(app)
            return
        }
        applyActiveSession(app, settings.keepAwakeEndEpochMs)
    }

    suspend fun activate(context: Context, minutes: Int = 0) {
        val app = context.applicationContext as? NewNetApplication ?: return
        val now = System.currentTimeMillis()
        val endEpochMs = KeepAwakeTimer.computeEndEpochMs(minutes, now)
        app.settingsStore.setKeepAwakeSession(
            enabled = true,
            endEpochMs = endEpochMs,
            durationMinutes = minutes,
        )
        applyActiveSession(app, endEpochMs)
        requestTileRefresh(app)
    }

    suspend fun addMinutes(context: Context, minutes: Int) {
        if (minutes <= 0) return
        val app = context.applicationContext as? NewNetApplication ?: return
        val settings = app.settingsStore.settings.first()
        val now = System.currentTimeMillis()
        val nextEnd = if (settings.keepAwakeEnabled && settings.keepAwakeEndEpochMs > now) {
            KeepAwakeTimer.addMinutes(settings.keepAwakeEndEpochMs, minutes, now)
        } else {
            KeepAwakeTimer.computeEndEpochMs(minutes, now)
        }
        app.settingsStore.setKeepAwakeSession(
            enabled = true,
            endEpochMs = nextEnd,
            durationMinutes = if (settings.keepAwakeEnabled) null else minutes,
        )
        applyActiveSession(app, nextEnd)
        requestTileRefresh(app)
    }

    suspend fun deactivate(context: Context) {
        val app = context.applicationContext as? NewNetApplication
        if (app != null) {
            app.settingsStore.setKeepAwakeSession(enabled = false, endEpochMs = 0L)
        }
        releaseResources()
        _runtimeState.value = KeepAwakeRuntimeState()
        if (app != null) requestTileRefresh(app)
    }

    /** Backwards-compatible toggle helper. */
    fun setEnabled(context: Context, enabled: Boolean) {
        scope.launch {
            if (enabled) {
                val app = context.applicationContext as? NewNetApplication
                val mins = app?.settingsStore?.settings?.first()?.keepAwakeDurationMinutes ?: 0
                activate(context, mins)
            } else {
                deactivate(context)
            }
        }
    }

    private fun applyActiveSession(app: NewNetApplication, endEpochMs: Long) {
        acquireWakeLock(app, endEpochMs)
        registerScreenOffReceiverIfNeeded(app)

        val now = System.currentTimeMillis()
        val initialRemaining = KeepAwakeTimer.computeRemainingSeconds(endEpochMs, now)
        _runtimeState.value = KeepAwakeRuntimeState(
            isActive = true,
            endEpochMs = endEpochMs,
            remainingSeconds = initialRemaining,
        )

        tickerJob?.cancel()
        tickerJob = if (endEpochMs > 0L) {
            scope.launch {
                while (true) {
                    delay(1_000L)
                    val remaining = KeepAwakeTimer.computeRemainingSeconds(endEpochMs, System.currentTimeMillis())
                    if (remaining != null && remaining <= 0) {
                        deactivate(app)
                        break
                    }
                    _runtimeState.value = _runtimeState.value.copy(remainingSeconds = remaining)
                }
            }
        } else {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireWakeLock(context: Context, endEpochMs: Long) {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val timeoutMs = if (endEpochMs > 0L) {
            (endEpochMs - System.currentTimeMillis()).coerceAtLeast(1_000L)
        } else {
            // Safety ceiling for indefinite mode: 12 hours max.
            12L * 60L * 60L * 1_000L
        }
        wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE,
            "NewNet:KeepAwake",
        ).apply {
            setReferenceCounted(false)
            acquire(timeoutMs)
        }
    }

    private fun registerScreenOffReceiverIfNeeded(app: NewNetApplication) {
        if (lockReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    scope.launch {
                        val disableOnLock = app.settingsStore.settings.first().keepAwakeDisableOnLock
                        if (disableOnLock) {
                            deactivate(app)
                        }
                    }
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        lockReceiver = receiver
        lockReceiverContext = app
    }

    private fun releaseResources() {
        tickerJob?.cancel()
        tickerJob = null
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        val receiver = lockReceiver
        val ctx = lockReceiverContext
        if (receiver != null && ctx != null) {
            runCatching { ctx.unregisterReceiver(receiver) }
        }
        lockReceiver = null
        lockReceiverContext = null
    }

    private fun requestTileRefresh(context: Context) {
        runCatching {
            TileService.requestListeningState(
                context,
                ComponentName(context, KeepAwakeTileService::class.java),
            )
        }
        runCatching {
            com.newnet.android.widget.KeepAwakeWidgetHelper.refreshAll(context)
        }
    }
}
