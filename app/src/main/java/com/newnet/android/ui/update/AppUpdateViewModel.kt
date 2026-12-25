package com.newnet.android.ui.update

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.BuildConfig
import com.newnet.android.NewNetApplication
import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.core.update.AvailableAppUpdate
import com.newnet.android.data.network.UpdateCheckResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class AppUpdateUiState(
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val status: String? = null,
    val error: String? = null,
    val isOnline: Boolean = true,
    val availableUpdate: AvailableAppUpdate? = null,
    val showDialog: Boolean = false,
    val pendingInstallIntent: Intent? = null,
)

/**
 * Shared update state for both the automatic in-app update pop-up (checked silently on launch
 * and opened directly from update notifications) and the Updates row inside Settings.
 */
class AppUpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NewNetApplication
    private val _state = MutableStateFlow(
        AppUpdateUiState(isOnline = app.connectivityMonitor.checkCurrentlyOnline()),
    )
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private var launchCheckDone = false

    init {
        viewModelScope.launch {
            app.connectivityMonitor.isOnline.collect { online ->
                val prev = _state.value
                _state.value = prev.copy(
                    isOnline = online,
                    error = if (online && prev.error == "No internet") null else prev.error,
                )
            }
        }
    }

    fun checkOnLaunchIfNeeded(forceShowDialog: Boolean = false) {
        if (!app.connectivityMonitor.checkCurrentlyOnline()) {
            _state.value = _state.value.copy(isOnline = false)
            return
        }
        if (forceShowDialog) {
            val existing = _state.value.availableUpdate
            if (existing != null) {
                _state.value = _state.value.copy(showDialog = true, error = null)
                return
            }
            checkForUpdate(silentOnUpToDateOrError = false, openDialogIfAvailable = true, ignoreSkipped = true)
            return
        }
        if (launchCheckDone) return
        launchCheckDone = true
        checkForUpdate(silentOnUpToDateOrError = true, openDialogIfAvailable = true, ignoreSkipped = false)
    }

    fun checkManually() {
        if (!app.connectivityMonitor.checkCurrentlyOnline()) {
            _state.value = _state.value.copy(isOnline = false, error = null, status = "No internet")
            return
        }
        checkForUpdate(silentOnUpToDateOrError = false, openDialogIfAvailable = true, ignoreSkipped = true)
    }

    private fun checkForUpdate(
        silentOnUpToDateOrError: Boolean,
        openDialogIfAvailable: Boolean,
        ignoreSkipped: Boolean,
    ) {
        if (_state.value.checking || _state.value.downloading) return
        viewModelScope.launch {
            _state.value = _state.value.copy(
                checking = true,
                error = if (silentOnUpToDateOrError) _state.value.error else null,
                status = if (silentOnUpToDateOrError) _state.value.status else null,
            )
            when (val res = app.appUpdateClient.checkForUpdate()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val skipped = app.settingsStore.settings.first().skippedUpdateTag
                    val shouldPop = openDialogIfAvailable && (ignoreSkipped || res.update.versionTag != skipped)
                    _state.value = _state.value.copy(
                        checking = false,
                        availableUpdate = res.update,
                        status = "${res.update.versionTag} available",
                        error = null,
                        showDialog = shouldPop,
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    _state.value = _state.value.copy(
                        checking = false,
                        availableUpdate = null,
                        showDialog = false,
                        status = if (silentOnUpToDateOrError) null else "Up to date",
                        error = null,
                    )
                }
                is UpdateCheckResult.Failure -> {
                    _state.value = _state.value.copy(
                        checking = false,
                        error = if (silentOnUpToDateOrError) null else FriendlyNetworkError.fromMessage(res.message),
                    )
                }
            }
        }
    }

    fun showDialog() {
        if (_state.value.availableUpdate != null) {
            _state.value = _state.value.copy(showDialog = true, error = null)
        }
    }

    fun dismissDialog() {
        _state.value = _state.value.copy(showDialog = false)
    }

    fun skipCurrentVersion() {
        val tag = _state.value.availableUpdate?.versionTag ?: return
        viewModelScope.launch {
            app.settingsStore.setSkippedUpdateTag(tag)
            _state.value = _state.value.copy(showDialog = false)
        }
    }

    fun downloadAndInstall() {
        if (!BuildConfig.SELF_UPDATE_ENABLED) return
        val update = _state.value.availableUpdate ?: return
        if (_state.value.downloading) return
        viewModelScope.launch {
            _state.value = _state.value.copy(
                downloading = true,
                progress = 0f,
                error = null,
                showDialog = true,
            )
            app.appUpdateClient.downloadAndBuildInstallIntent(update) { progress ->
                _state.value = _state.value.copy(progress = progress)
            }.onSuccess { installIntent ->
                _state.value = _state.value.copy(
                    downloading = false,
                    progress = 1f,
                    pendingInstallIntent = installIntent,
                )
            }.onFailure { err ->
                _state.value = _state.value.copy(
                    downloading = false,
                    error = FriendlyNetworkError.from(err),
                )
            }
        }
    }

    fun onInstallIntentLaunched() {
        _state.value = _state.value.copy(pendingInstallIntent = null)
    }
}
