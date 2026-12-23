package com.newnet.android.core.scrobble

enum class ScrobbleProvider {
    LAST_FM,
    LISTEN_BRAINZ,
}

enum class ProviderScrobbleState {
    DISCONNECTED,
    PENDING,
    SCROBBLED,
    FAILED,
}

data class TrackInfo(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val sourcePackage: String = "",
    val artworkUrl: String? = null,
) {
    /** Stable key identifying this track across metadata updates. */
    val trackKey: String
        get() = "${artist.trim().lowercase()}::${title.trim().lowercase()}"

    val isValid: Boolean
        get() = title.isNotBlank() && artist.isNotBlank()
}

data class ScrobbleCandidate(
    val track: TrackInfo,
    val startedAtEpochSec: Long,
    val provider: ScrobbleProvider,
    val attemptCount: Int = 0,
)

data class PlaybackProgress(
    val track: TrackInfo,
    val isPlaying: Boolean,
    val positionMs: Long,
    val accumulatedPlayMs: Long,
    val startedAtEpochSec: Long,
    val loopIndex: Int,
    val lastFmState: ProviderScrobbleState,
    val listenBrainzState: ProviderScrobbleState,
)
