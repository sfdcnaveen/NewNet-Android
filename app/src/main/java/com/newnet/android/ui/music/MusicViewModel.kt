package com.newnet.android.ui.music

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.newnet.android.NewNetApplication
import com.newnet.android.data.local.ProviderCredentialsStatus
import com.newnet.android.data.local.ScrobbleEntity
import com.newnet.android.service.LivePlaybackUiState
import com.newnet.android.service.MediaNotificationListenerService
import com.newnet.android.service.PlaybackStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MusicUiState(
    val playback: LivePlaybackUiState = LivePlaybackUiState(),
    val recentScrobbles: List<ScrobbleEntity> = emptyList(),
    val pendingQueueCount: Int = 0,
    val notificationAccessGranted: Boolean = false,
    val credentialsStatus: ProviderCredentialsStatus = ProviderCredentialsStatus(),
)

class MusicViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NewNetApplication
    private val accessGranted = MutableStateFlow(
        MediaNotificationListenerService.isNotificationAccessEnabled(application),
    )

    val uiState: StateFlow<MusicUiState> = combine(
        PlaybackStateHolder.state,
        app.scrobbleRepository.recentScrobbles,
        app.scrobbleRepository.pendingCount,
        accessGranted,
        app.tokenStore.statusFlow,
    ) { playback, recent, pending, granted, creds ->
        MusicUiState(
            playback = playback,
            recentScrobbles = recent,
            pendingQueueCount = pending,
            notificationAccessGranted = granted,
            credentialsStatus = creds,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MusicUiState(
            notificationAccessGranted = accessGranted.value,
        ),
    )

    fun refreshPermission() {
        accessGranted.value = MediaNotificationListenerService.isNotificationAccessEnabled(getApplication())
    }

    fun togglePlayPause() {
        PlaybackStateHolder.onTogglePlayPause?.invoke()
    }

    fun skipNext() {
        PlaybackStateHolder.onSkipNext?.invoke()
    }

    fun skipPrevious() {
        PlaybackStateHolder.onSkipPrevious?.invoke()
    }

    fun clearRecentScrobbles() {
        viewModelScope.launch {
            app.scrobbleRepository.clearRecentScrobbles()
        }
    }
}
