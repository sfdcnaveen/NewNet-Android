package com.newnet.android.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.NewNetApplication
import com.newnet.android.data.local.AppSettings
import com.newnet.android.ui.theme.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val isOnline: Boolean = true,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NewNetApplication

    val uiState: StateFlow<SettingsUiState> = combine(
        app.settingsStore.settings,
        app.connectivityMonitor.isOnline,
    ) { settings, online ->
        SettingsUiState(
            settings = settings,
            isOnline = online,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(isOnline = app.connectivityMonitor.checkCurrentlyOnline()),
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { app.settingsStore.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { app.settingsStore.setDynamicColor(enabled) }
    }

    fun setKeepAwakeDisableOnLock(enabled: Boolean) {
        viewModelScope.launch { app.settingsStore.setKeepAwakeDisableOnLock(enabled) }
    }
}
