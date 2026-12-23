package com.newnet.android.ui.settings

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.NewNetApplication
import com.newnet.android.core.update.AvailableAppUpdate
import com.newnet.android.data.local.AppSettings
import com.newnet.android.data.local.ProviderCredentialsStatus
import com.newnet.android.data.network.ApiResult
import com.newnet.android.data.network.UpdateCheckResult
import com.newnet.android.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsTransientState(
    val lastFmBusy: Boolean = false,
    val lastFmError: String? = null,
    val lastFmAuthUrlToOpen: String? = null,
    val lastFmAwaitingApproval: Boolean = false,
    val listenBrainzBusy: Boolean = false,
    val listenBrainzError: String? = null,
    val ytdlpBusy: Boolean = false,
    val ytdlpError: String? = null,
    val showLastFmDialog: Boolean = false,
    val showListenBrainzDialog: Boolean = false,
    val appUpdateChecking: Boolean = false,
    val appUpdateDownloading: Boolean = false,
    val appUpdateProgress: Float = 0f,
    val appUpdateStatus: String? = null,
    val appUpdateError: String? = null,
    val availableAppUpdate: AvailableAppUpdate? = null,
    val pendingInstallIntent: Intent? = null,
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val credentials: ProviderCredentialsStatus = ProviderCredentialsStatus(),
    val transient: SettingsTransientState = SettingsTransientState(),
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NewNetApplication
    private val transient = MutableStateFlow(SettingsTransientState())

    val uiState: StateFlow<SettingsUiState> = combine(
        app.settingsStore.settings,
        app.tokenStore.statusFlow,
        transient,
    ) { settings, creds, trans ->
        SettingsUiState(
            settings = settings,
            credentials = creds,
            transient = trans,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { app.settingsStore.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { app.settingsStore.setDynamicColor(enabled) }
    }

    fun setScrobblingEnabled(enabled: Boolean) {
        viewModelScope.launch { app.settingsStore.setScrobblingEnabled(enabled) }
    }

    private var pendingLastFmApiKey: String = ""
    private var pendingLastFmApiSecret: String = ""
    private var pendingLastFmToken: String = ""

    fun openLastFmDialog() {
        clearPendingLastFmAuth()
        transient.value = transient.value.copy(
            showLastFmDialog = true,
            lastFmError = null,
            lastFmAuthUrlToOpen = null,
            lastFmAwaitingApproval = false,
        )
    }

    fun dismissLastFmDialog() {
        clearPendingLastFmAuth()
        transient.value = transient.value.copy(
            showLastFmDialog = false,
            lastFmError = null,
            lastFmAuthUrlToOpen = null,
            lastFmAwaitingApproval = false,
        )
    }

    fun onLastFmAuthUrlOpened() {
        transient.value = transient.value.copy(lastFmAuthUrlToOpen = null)
    }

    fun startLastFmAuth(apiKey: String, apiSecret: String) {
        if (apiKey.isBlank() || apiSecret.isBlank()) {
            transient.value = transient.value.copy(lastFmError = "API Key and Secret required")
            return
        }
        viewModelScope.launch {
            transient.value = transient.value.copy(lastFmBusy = true, lastFmError = null)
            when (val res = app.scrobbleRepository.startLastFmWebAuth(apiKey, apiSecret)) {
                is ApiResult.Success -> {
                    pendingLastFmApiKey = apiKey.trim()
                    pendingLastFmApiSecret = apiSecret.trim()
                    pendingLastFmToken = res.data.first
                    transient.value = transient.value.copy(
                        lastFmBusy = false,
                        lastFmAwaitingApproval = true,
                        lastFmAuthUrlToOpen = res.data.second,
                        lastFmError = null,
                    )
                }
                is ApiResult.Failure -> {
                    transient.value = transient.value.copy(lastFmBusy = false, lastFmError = res.message)
                }
            }
        }
    }

    fun confirmLastFmAuth() {
        if (pendingLastFmToken.isBlank() || pendingLastFmApiKey.isBlank() || pendingLastFmApiSecret.isBlank()) {
            transient.value = transient.value.copy(lastFmError = "Authorize first")
            return
        }
        viewModelScope.launch {
            transient.value = transient.value.copy(lastFmBusy = true, lastFmError = null)
            when (
                val res = app.scrobbleRepository.finishLastFmWebAuth(
                    apiKey = pendingLastFmApiKey,
                    apiSecret = pendingLastFmApiSecret,
                    token = pendingLastFmToken,
                )
            ) {
                is ApiResult.Success -> {
                    clearPendingLastFmAuth()
                    transient.value = transient.value.copy(
                        lastFmBusy = false,
                        showLastFmDialog = false,
                        lastFmAwaitingApproval = false,
                        lastFmAuthUrlToOpen = null,
                        lastFmError = null,
                    )
                }
                is ApiResult.Failure -> {
                    transient.value = transient.value.copy(lastFmBusy = false, lastFmError = res.message)
                }
            }
        }
    }

    private fun clearPendingLastFmAuth() {
        pendingLastFmApiKey = ""
        pendingLastFmApiSecret = ""
        pendingLastFmToken = ""
    }

    fun disconnectLastFm() {
        viewModelScope.launch {
            app.tokenStore.clearLastFm()
            transient.value = transient.value.copy(lastFmError = null)
        }
    }

    fun openListenBrainzDialog() {
        transient.value = transient.value.copy(showListenBrainzDialog = true, listenBrainzError = null)
    }

    fun dismissListenBrainzDialog() {
        transient.value = transient.value.copy(showListenBrainzDialog = false, listenBrainzError = null)
    }

    fun connectListenBrainz(token: String) {
        if (token.isBlank()) {
            transient.value = transient.value.copy(listenBrainzError = "Token required")
            return
        }
        viewModelScope.launch {
            transient.value = transient.value.copy(listenBrainzBusy = true, listenBrainzError = null)
            when (val res = app.scrobbleRepository.connectListenBrainz(token)) {
                is ApiResult.Success -> {
                    transient.value = transient.value.copy(
                        listenBrainzBusy = false,
                        showListenBrainzDialog = false,
                        listenBrainzError = null,
                    )
                }
                is ApiResult.Failure -> {
                    transient.value = transient.value.copy(listenBrainzBusy = false, listenBrainzError = res.message)
                }
            }
        }
    }

    fun disconnectListenBrainz() {
        viewModelScope.launch {
            app.tokenStore.clearListenBrainz()
            transient.value = transient.value.copy(listenBrainzError = null)
        }
    }

    fun retryScrobbles() {
        viewModelScope.launch {
            app.scrobbleRepository.retryPendingQueue()
        }
    }

    fun updateYtDlp() {
        viewModelScope.launch {
            transient.value = transient.value.copy(ytdlpBusy = true, ytdlpError = null)
            app.downloadRepository.updateYtDlp("stable")
                .onSuccess { status ->
                    app.settingsStore.setYtdlpVersion(status)
                    transient.value = transient.value.copy(ytdlpBusy = false, ytdlpError = null)
                }
                .onFailure { err ->
                    transient.value = transient.value.copy(
                        ytdlpBusy = false,
                        ytdlpError = err.message ?: "Update failed",
                    )
                }
        }
    }

    fun checkForAppUpdate() {
        if (transient.value.appUpdateChecking || transient.value.appUpdateDownloading) return
        viewModelScope.launch {
            transient.value = transient.value.copy(
                appUpdateChecking = true,
                appUpdateError = null,
                appUpdateStatus = null,
            )
            when (val res = app.appUpdateClient.checkForUpdate()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    transient.value = transient.value.copy(
                        appUpdateChecking = false,
                        availableAppUpdate = res.update,
                        appUpdateStatus = "${res.update.versionTag} available",
                        appUpdateError = null,
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    transient.value = transient.value.copy(
                        appUpdateChecking = false,
                        availableAppUpdate = null,
                        appUpdateStatus = "Up to date",
                        appUpdateError = null,
                    )
                }
                is UpdateCheckResult.Failure -> {
                    transient.value = transient.value.copy(
                        appUpdateChecking = false,
                        appUpdateError = res.message,
                    )
                }
            }
        }
    }

    fun downloadAndInstallAppUpdate() {
        val update = transient.value.availableAppUpdate ?: return
        if (transient.value.appUpdateDownloading) return
        viewModelScope.launch {
            transient.value = transient.value.copy(
                appUpdateDownloading = true,
                appUpdateProgress = 0f,
                appUpdateError = null,
            )
            app.appUpdateClient.downloadAndBuildInstallIntent(update) { progress ->
                transient.value = transient.value.copy(appUpdateProgress = progress)
            }.onSuccess { installIntent ->
                transient.value = transient.value.copy(
                    appUpdateDownloading = false,
                    appUpdateProgress = 1f,
                    pendingInstallIntent = installIntent,
                )
            }.onFailure { err ->
                transient.value = transient.value.copy(
                    appUpdateDownloading = false,
                    appUpdateError = err.message ?: "Download failed",
                )
            }
        }
    }

    fun onInstallIntentLaunched() {
        transient.value = transient.value.copy(pendingInstallIntent = null)
    }
}
