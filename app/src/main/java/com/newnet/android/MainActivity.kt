package com.newnet.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.newnet.android.core.download.UrlValidator
import com.newnet.android.core.torrent.TorrentUtils
import com.newnet.android.data.local.AppSettings
import com.newnet.android.service.KeepAwakeController
import com.newnet.android.service.NetworkSpeedService
import com.newnet.android.ui.navigation.NewNetApp
import com.newnet.android.ui.theme.NewNetTheme
import com.newnet.android.ui.theme.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var sharedUrl by mutableStateOf<String?>(null)
    private var sharedMagnet by mutableStateOf<String?>(null)
    private var sharedTorrentUri by mutableStateOf<android.net.Uri?>(null)
    private var openSettingsRequest by mutableStateOf(false)
    private var showUpdateDialogRequest by mutableStateOf(false)
    private var openTabRequest by mutableStateOf<String?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) reconcileLiveSpeedService()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        reconcileLiveSpeedService()

        val app = application as NewNetApplication

        setContent {
            val settings by app.settingsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Keep status bar and navigation bar icons dark in Light mode and light in Dark mode,
            // even when the in-app theme overrides the phone's system theme.
            LaunchedEffect(darkTheme) {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }

            LaunchedEffect(settings.keepAwakeEnabled) {
                if (settings.keepAwakeEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            NewNetTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
            ) {
                NewNetApp(
                    enabledTabs = settings.enabledTabs,
                    tabOrder = settings.tabOrder,
                    sharedUrl = sharedUrl,
                    onSharedUrlConsumed = { sharedUrl = null },
                    sharedMagnet = sharedMagnet,
                    onSharedMagnetConsumed = { sharedMagnet = null },
                    sharedTorrentUri = sharedTorrentUri,
                    onSharedTorrentUriConsumed = { sharedTorrentUri = null },
                    openSettingsRequest = openSettingsRequest,
                    onOpenSettingsConsumed = { openSettingsRequest = false },
                    showUpdateDialogRequest = showUpdateDialogRequest,
                    onShowUpdateDialogConsumed = { showUpdateDialogRequest = false },
                    openTabRequest = openTabRequest,
                    onOpenTabConsumed = { openTabRequest = null },
                    onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reconcileLiveSpeedService()
        lifecycleScope.launch { KeepAwakeController.reconcile(this@MainActivity) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    /**
     * Ensures the Live Speed foreground notification stays active whenever the user
     * has Live Speed turned on (including after app updates, reinstalls, or reboots).
     */
    private fun reconcileLiveSpeedService() {
        val app = application as NewNetApplication
        lifecycleScope.launch {
            val enabled = app.settingsStore.settings.first().liveSpeedEnabled
            if (!enabled) return@launch
            if (NetworkSpeedService.trafficState.value.isRunning) return@launch
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return@launch
            }
            val startIntent = Intent(this@MainActivity, NetworkSpeedService::class.java).apply {
                action = NetworkSpeedService.ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(this@MainActivity, startIntent)
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) {
            openSettingsRequest = true
            intent.removeExtra(EXTRA_OPEN_SETTINGS)
        }
        if (intent.getBooleanExtra(EXTRA_SHOW_UPDATE_DIALOG, false)) {
            showUpdateDialogRequest = true
            intent.removeExtra(EXTRA_SHOW_UPDATE_DIALOG)
        }
        intent.getStringExtra(EXTRA_OPEN_TAB)?.let { tab ->
            openTabRequest = tab
            intent.removeExtra(EXTRA_OPEN_TAB)
        }
        if (intent.action == Intent.ACTION_VIEW) {
            val data = intent.data
            if (data != null && data.scheme?.equals("magnet", ignoreCase = true) == true) {
                sharedMagnet = data.toString()
                openTabRequest = "torrents"
                intent.action = Intent.ACTION_MAIN
                intent.data = null
            } else if (data != null && (intent.type == "application/x-bittorrent" || data.path?.endsWith(".torrent", ignoreCase = true) == true)) {
                sharedTorrentUri = data
                openTabRequest = "torrents"
                intent.action = Intent.ACTION_MAIN
                intent.data = null
            }
        }
        if (intent.action == Intent.ACTION_SEND) {
            val mime = intent.type.orEmpty()
            if (mime.startsWith("text/") || mime.isEmpty()) {
                val rawText = buildString {
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.let { append(it) }
                    if (isEmpty() && intent.clipData != null && intent.clipData!!.itemCount > 0) {
                        intent.clipData!!.getItemAt(0)?.coerceToText(this@MainActivity)?.let {
                            append(it)
                        }
                    }
                }
                val magnet = TorrentUtils.extractFirstMagnetUri(rawText)
                if (magnet != null) {
                    sharedMagnet = magnet
                    openTabRequest = "torrents"
                    intent.action = Intent.ACTION_MAIN
                } else {
                    UrlValidator.extractFirstHttpsUrl(rawText)?.let { url ->
                        sharedUrl = url
                        intent.action = Intent.ACTION_MAIN
                    }
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_SETTINGS = "open_settings"
        const val EXTRA_SHOW_UPDATE_DIALOG = "show_update_dialog"
        const val EXTRA_OPEN_TAB = "open_tab"
    }
}
