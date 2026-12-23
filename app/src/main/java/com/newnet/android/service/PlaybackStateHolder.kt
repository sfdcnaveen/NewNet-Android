package com.newnet.android.service

import android.graphics.Bitmap
import com.newnet.android.core.scrobble.PlaybackProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LivePlaybackUiState(
    val progress: PlaybackProgress? = null,
    val artworkBitmap: Bitmap? = null,
    val artworkUrl: String? = null,
    val listenerConnected: Boolean = false,
)

/**
 * Shared in-process state bridge between MediaNotificationListenerService and the Compose UI.
 */
object PlaybackStateHolder {
    private val _state = MutableStateFlow(LivePlaybackUiState())
    val state: StateFlow<LivePlaybackUiState> = _state.asStateFlow()

    @Volatile
    var onSkipNext: (() -> Unit)? = null

    @Volatile
    var onSkipPrevious: (() -> Unit)? = null

    @Volatile
    var onTogglePlayPause: (() -> Unit)? = null

    fun updateListenerConnected(connected: Boolean) {
        _state.value = _state.value.copy(listenerConnected = connected)
    }

    fun updatePlayback(progress: PlaybackProgress?, artworkBitmap: Bitmap?, artworkUrl: String?) {
        _state.value = _state.value.copy(
            progress = progress,
            artworkBitmap = artworkBitmap,
            artworkUrl = artworkUrl,
        )
    }

    fun updateArtworkUrl(trackKey: String, url: String?) {
        val current = _state.value
        if (current.progress?.track?.trackKey == trackKey) {
            _state.value = current.copy(artworkUrl = url)
        }
    }

    fun clear() {
        _state.value = _state.value.copy(
            progress = null,
            artworkBitmap = null,
            artworkUrl = null,
        )
    }
}
