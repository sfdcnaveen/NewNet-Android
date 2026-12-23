package com.newnet.android.core.scrobble

/**
 * Pure state machine managing scrobble eligibility, duplicate prevention, loop detection,
 * and per-provider completion tracking (outlined -> filled status).
 *
 * Eligibility rule:
 * - Track must be at least 30 seconds long (when duration is known).
 * - Scrobble triggers after playing the first 30 seconds (configurable via [minPlayThresholdMs]).
 */
class ScrobbleEngine(
    private val minTrackDurationMs: Long = 30_000L,
    private val minPlayThresholdMs: Long = 30_000L,
    private val scrobbleAfterSecondsMs: Long = 30_000L,
) {
    private var currentTrack: TrackInfo? = null
    private var startedAtEpochSec: Long = 0L
    private var accumulatedPlayMs: Long = 0L
    private var lastTickElapsedMs: Long? = null
    private var lastPositionMs: Long = 0L
    private var isPlaying: Boolean = false
    private var loopIndex: Int = 0
    private val scrobbledProviders = mutableSetOf<ScrobbleProvider>()
    private val failedProviders = mutableSetOf<ScrobbleProvider>()
    private val connectedProviders = mutableSetOf<ScrobbleProvider>()
    private var lastScrobbledKeyAndLoop: String? = null

    fun setConnectedProviders(providers: Set<ScrobbleProvider>) {
        connectedProviders.clear()
        connectedProviders.addAll(providers)
    }

    fun requiredPlayMs(durationMs: Long): Long {
        if (durationMs <= 0L) return minPlayThresholdMs
        return scrobbleAfterSecondsMs.coerceAtMost(durationMs)
    }

    fun onTrackUpdate(
        track: TrackInfo,
        playing: Boolean,
        positionMs: Long,
        nowEpochSec: Long,
        nowElapsedMs: Long,
    ): List<ScrobbleCandidate> {
        val previous = currentTrack
        if (previous == null || previous.trackKey != track.trackKey) {
            currentTrack = track
            startedAtEpochSec = nowEpochSec
            accumulatedPlayMs = 0L
            lastPositionMs = positionMs.coerceAtLeast(0L)
            lastTickElapsedMs = if (playing) nowElapsedMs else null
            isPlaying = playing
            loopIndex = 0
            scrobbledProviders.clear()
            failedProviders.clear()
            lastScrobbledKeyAndLoop = null
            return emptyList()
        }

        // Loop / replay detection: track jumped back near the beginning after significant playback.
        val trackRestarted = isNearStart(positionMs) &&
            (lastPositionMs > minTrackDurationMs || accumulatedPlayMs > minTrackDurationMs)
        if (trackRestarted) {
            loopIndex += 1
            accumulatedPlayMs = 0L
            startedAtEpochSec = nowEpochSec
            scrobbledProviders.clear()
            failedProviders.clear()
            lastScrobbledKeyAndLoop = null
        }

        // Advance accumulated play time when previously playing.
        if (isPlaying && lastTickElapsedMs != null) {
            val delta = (nowElapsedMs - lastTickElapsedMs!!).coerceIn(0L, 15_000L)
            accumulatedPlayMs += delta
        }

        // Keep freshest metadata (e.g. artworkUrl or duration arriving late).
        currentTrack = track
        isPlaying = playing
        lastPositionMs = positionMs.coerceAtLeast(0L)
        lastTickElapsedMs = if (playing) nowElapsedMs else null

        return evaluateEligibility()
    }

    fun onTick(nowElapsedMs: Long, positionMs: Long? = null): List<ScrobbleCandidate> {
        val track = currentTrack ?: return emptyList()
        if (!isPlaying) return emptyList()

        val prevElapsed = lastTickElapsedMs
        if (prevElapsed != null) {
            val delta = (nowElapsedMs - prevElapsed).coerceIn(0L, 15_000L)
            accumulatedPlayMs += delta
        }
        lastTickElapsedMs = nowElapsedMs

        if (positionMs != null) {
            if (isNearStart(positionMs) && (lastPositionMs > minTrackDurationMs || accumulatedPlayMs > minTrackDurationMs)) {
                loopIndex += 1
                accumulatedPlayMs = 0L
                startedAtEpochSec += (lastPositionMs / 1000L).coerceAtLeast(1L)
                scrobbledProviders.clear()
                failedProviders.clear()
                lastScrobbledKeyAndLoop = null
            }
            lastPositionMs = positionMs.coerceAtLeast(0L)
        }

        if (!track.isValid) return emptyList()
        return evaluateEligibility()
    }

    fun onPlaybackStopped(nowElapsedMs: Long) {
        if (isPlaying && lastTickElapsedMs != null) {
            val delta = (nowElapsedMs - lastTickElapsedMs!!).coerceIn(0L, 15_000L)
            accumulatedPlayMs += delta
        }
        isPlaying = false
        lastTickElapsedMs = null
    }

    fun markScrobbled(trackKey: String, provider: ScrobbleProvider, loop: Int = loopIndex) {
        if (currentTrack?.trackKey == trackKey && loop == loopIndex) {
            scrobbledProviders.add(provider)
            failedProviders.remove(provider)
        }
    }

    fun markFailed(trackKey: String, provider: ScrobbleProvider, loop: Int = loopIndex) {
        if (currentTrack?.trackKey == trackKey && loop == loopIndex && provider !in scrobbledProviders) {
            failedProviders.add(provider)
        }
    }

    fun clear() {
        currentTrack = null
        startedAtEpochSec = 0L
        accumulatedPlayMs = 0L
        lastTickElapsedMs = null
        lastPositionMs = 0L
        isPlaying = false
        loopIndex = 0
        scrobbledProviders.clear()
        failedProviders.clear()
        lastScrobbledKeyAndLoop = null
    }

    fun currentSnapshot(): PlaybackProgress? {
        val track = currentTrack ?: return null
        return PlaybackProgress(
            track = track,
            isPlaying = isPlaying,
            positionMs = lastPositionMs,
            accumulatedPlayMs = accumulatedPlayMs,
            startedAtEpochSec = startedAtEpochSec,
            loopIndex = loopIndex,
            lastFmState = providerState(ScrobbleProvider.LAST_FM),
            listenBrainzState = providerState(ScrobbleProvider.LISTEN_BRAINZ),
        )
    }

    private fun providerState(provider: ScrobbleProvider): ProviderScrobbleState {
        return when {
            provider !in connectedProviders -> ProviderScrobbleState.DISCONNECTED
            provider in scrobbledProviders -> ProviderScrobbleState.SCROBBLED
            provider in failedProviders -> ProviderScrobbleState.FAILED
            else -> ProviderScrobbleState.PENDING
        }
    }

    private fun evaluateEligibility(): List<ScrobbleCandidate> {
        val track = currentTrack ?: return emptyList()
        if (!track.isValid) return emptyList()
        if (track.durationMs in 1 until minTrackDurationMs) return emptyList()

        val threshold = requiredPlayMs(track.durationMs)
        if (accumulatedPlayMs < threshold) return emptyList()

        val loopKey = "${track.trackKey}#$loopIndex"
        if (lastScrobbledKeyAndLoop == loopKey) return emptyList()

        val dueProviders = connectedProviders.filter { it !in scrobbledProviders }
        if (dueProviders.isEmpty()) return emptyList()

        lastScrobbledKeyAndLoop = loopKey
        return dueProviders.map { provider ->
            ScrobbleCandidate(
                track = track,
                startedAtEpochSec = startedAtEpochSec,
                provider = provider,
            )
        }
    }

    private fun isNearStart(positionMs: Long): Boolean {
        return positionMs in 0L..5_000L
    }
}
