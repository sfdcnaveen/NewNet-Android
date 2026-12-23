package com.newnet.android.data.repository

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.newnet.android.core.scrobble.ScrobbleCandidate
import com.newnet.android.core.scrobble.ScrobbleProvider
import com.newnet.android.core.scrobble.TrackInfo
import com.newnet.android.data.local.NewNetDatabase
import com.newnet.android.data.local.PendingScrobbleEntity
import com.newnet.android.data.local.ScrobbleEntity
import com.newnet.android.data.local.SecureTokenStore
import com.newnet.android.data.network.ApiResult
import com.newnet.android.data.network.ArtworkLookupClient
import com.newnet.android.data.network.LastFmClient
import com.newnet.android.data.network.ListenBrainzClient
import com.newnet.android.service.ScrobbleRetryWorker
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.TimeUnit

class ScrobbleRepository(
    private val context: Context,
    private val database: NewNetDatabase,
    val tokenStore: SecureTokenStore,
    private val lastFmClient: LastFmClient = LastFmClient(),
    private val listenBrainzClient: ListenBrainzClient = ListenBrainzClient(),
    private val artworkClient: ArtworkLookupClient = ArtworkLookupClient(),
) {
    private val scrobbleDao = database.scrobbleDao()

    val recentScrobbles: Flow<List<ScrobbleEntity>> = scrobbleDao.observeRecent()
    val pendingCount: Flow<Int> = scrobbleDao.observePendingCount()

    suspend fun getConnectedProviders(): Set<ScrobbleProvider> {
        val result = mutableSetOf<ScrobbleProvider>()
        if (tokenStore.getLastFm() != null) result.add(ScrobbleProvider.LAST_FM)
        if (tokenStore.getListenBrainz() != null) result.add(ScrobbleProvider.LISTEN_BRAINZ)
        return result
    }

    suspend fun resolveArtworkUrl(track: TrackInfo): String? {
        return artworkClient.findArtworkUrl(track.artist, track.title, track.album)
    }

    suspend fun sendNowPlaying(track: TrackInfo) {
        tokenStore.getLastFm()?.let { creds ->
            when (val res = lastFmClient.updateNowPlaying(creds, track)) {
                is ApiResult.Success -> tokenStore.setLastFmError(null)
                is ApiResult.Failure -> if (res.isAuthError) tokenStore.setLastFmError(res.message)
            }
        }
        tokenStore.getListenBrainz()?.let { creds ->
            when (val res = listenBrainzClient.submitNowPlaying(creds, track)) {
                is ApiResult.Success -> tokenStore.setListenBrainzError(null)
                is ApiResult.Failure -> if (res.isAuthError) tokenStore.setListenBrainzError(res.message)
            }
        }
    }

    /**
     * Submits a scrobble candidate to its provider. On failure, queues it offline for
     * bounded exponential retry via WorkManager.
     */
    suspend fun submitScrobble(candidate: ScrobbleCandidate, artworkUrl: String?): Boolean {
        val result = when (candidate.provider) {
            ScrobbleProvider.LAST_FM -> {
                val creds = tokenStore.getLastFm() ?: return false
                val res = lastFmClient.scrobble(creds, candidate.track, candidate.startedAtEpochSec)
                when (res) {
                    is ApiResult.Success -> tokenStore.setLastFmError(null)
                    is ApiResult.Failure -> tokenStore.setLastFmError(res.message)
                }
                res
            }

            ScrobbleProvider.LISTEN_BRAINZ -> {
                val creds = tokenStore.getListenBrainz() ?: return false
                val res = listenBrainzClient.scrobble(creds, candidate.track, candidate.startedAtEpochSec)
                when (res) {
                    is ApiResult.Success -> tokenStore.setListenBrainzError(null)
                    is ApiResult.Failure -> tokenStore.setListenBrainzError(res.message)
                }
                res
            }
        }

        return if (result is ApiResult.Success) {
            recordRecentIfUnique(candidate.track, artworkUrl, candidate.startedAtEpochSec * 1000L)
            true
        } else {
            val failed = result as ApiResult.Failure
            if (!failed.isAuthError) {
                scrobbleDao.insertPending(
                    PendingScrobbleEntity(
                        provider = candidate.provider.name,
                        title = candidate.track.title,
                        artist = candidate.track.artist,
                        album = candidate.track.album,
                        durationMs = candidate.track.durationMs,
                        startedAtEpochSec = candidate.startedAtEpochSec,
                    ),
                )
                scheduleRetryWorker()
            }
            false
        }
    }

    suspend fun retryPendingQueue(): Int {
        val items = scrobbleDao.getAllPending()
        if (items.isEmpty()) return 0

        var succeeded = 0
        for (item in items) {
            if (item.attemptCount >= MAX_RETRY_ATTEMPTS) {
                scrobbleDao.deletePending(item.id)
                continue
            }
            val track = TrackInfo(
                title = item.title,
                artist = item.artist,
                album = item.album,
                durationMs = item.durationMs,
            )
            val result = when (runCatching { ScrobbleProvider.valueOf(item.provider) }.getOrNull()) {
                ScrobbleProvider.LAST_FM -> {
                    val creds = tokenStore.getLastFm() ?: continue
                    lastFmClient.scrobble(creds, track, item.startedAtEpochSec)
                }
                ScrobbleProvider.LISTEN_BRAINZ -> {
                    val creds = tokenStore.getListenBrainz() ?: continue
                    listenBrainzClient.scrobble(creds, track, item.startedAtEpochSec)
                }
                null -> {
                    scrobbleDao.deletePending(item.id)
                    continue
                }
            }
            if (result is ApiResult.Success) {
                scrobbleDao.deletePending(item.id)
                recordRecentIfUnique(track, null, item.startedAtEpochSec * 1000L)
                succeeded++
            } else {
                scrobbleDao.updatePendingAttempt(
                    id = item.id,
                    attemptCount = item.attemptCount + 1,
                    lastAttemptMs = System.currentTimeMillis(),
                )
            }
        }
        return succeeded
    }

    suspend fun clearRecentScrobbles() {
        scrobbleDao.clearRecent()
    }

    suspend fun startLastFmWebAuth(apiKey: String, apiSecret: String): ApiResult<Pair<String, String>> {
        val res = lastFmClient.getAuthToken(apiKey, apiSecret)
        return when (res) {
            is ApiResult.Success -> {
                val url = lastFmClient.buildAuthorizationUrl(apiKey, res.data)
                ApiResult.Success(res.data to url)
            }
            is ApiResult.Failure -> res
        }
    }

    suspend fun finishLastFmWebAuth(
        apiKey: String,
        apiSecret: String,
        token: String,
    ): ApiResult<String> {
        val res = lastFmClient.exchangeTokenForSession(apiKey, apiSecret, token)
        return when (res) {
            is ApiResult.Success -> {
                tokenStore.saveLastFm(apiKey, apiSecret, res.data.sessionKey, res.data.username)
                ApiResult.Success(res.data.username)
            }
            is ApiResult.Failure -> res
        }
    }

    suspend fun connectLastFm(
        apiKey: String,
        apiSecret: String,
        username: String,
        password: String,
    ): ApiResult<String> {
        val res = lastFmClient.createMobileSession(apiKey, apiSecret, username, password)
        return when (res) {
            is ApiResult.Success -> {
                tokenStore.saveLastFm(apiKey, apiSecret, res.data.sessionKey, res.data.username)
                ApiResult.Success(res.data.username)
            }
            is ApiResult.Failure -> res
        }
    }

    suspend fun connectListenBrainz(token: String): ApiResult<String> {
        val res = listenBrainzClient.validateToken(token)
        return when (res) {
            is ApiResult.Success -> {
                tokenStore.saveListenBrainz(token, res.data)
                ApiResult.Success(res.data)
            }
            is ApiResult.Failure -> res
        }
    }

    private suspend fun recordRecentIfUnique(
        track: TrackInfo,
        artworkUrl: String?,
        timestampMs: Long,
    ) {
        // Avoid duplicate row in Recent Scrobbles when both Last.fm and ListenBrainz succeed
        // for the same playback session.
        val existingCount = scrobbleDao.countRecentForKey(
            trackKey = track.trackKey,
            sinceMs = timestampMs - 60_000L,
        )
        if (existingCount == 0) {
            scrobbleDao.insertRecent(
                ScrobbleEntity(
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    artworkUrl = artworkUrl,
                    timestampEpochMs = timestampMs,
                    trackKey = track.trackKey,
                ),
            )
        }
    }

    private fun scheduleRetryWorker() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<ScrobbleRetryWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            RETRY_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        private const val RETRY_WORK_NAME = "newnet_scrobble_retry"
        private const val MAX_RETRY_ATTEMPTS = 8
    }
}
