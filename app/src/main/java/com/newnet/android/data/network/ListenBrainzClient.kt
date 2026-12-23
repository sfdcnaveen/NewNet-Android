package com.newnet.android.data.network

import com.newnet.android.core.scrobble.TrackInfo
import com.newnet.android.data.local.ListenBrainzCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.net.ssl.SSLException

class ListenBrainzClient(
    private val httpClient: OkHttpClient = HttpClientProvider.client,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    suspend fun validateToken(token: String): ApiResult<String> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        executeWithTlsRetry { forceFreshConnection ->
            val builder = Request.Builder()
                .url("$BASE_URL/1/validate-token")
                .header("Authorization", "Token $cleanToken")
                .header("User-Agent", USER_AGENT)
                .get()
            if (forceFreshConnection) builder.header("Connection", "close")
            httpClient.newCall(builder.build()).execute().use { response ->
                val text = response.body.string()
                if (!response.isSuccessful) {
                    return@executeWithTlsRetry ApiResult.Failure(
                        "HTTP ${response.code}",
                        isAuthError = response.code == 401 || response.code == 403,
                    )
                }
                val root = json.parseToJsonElement(text).jsonObject
                val valid = root["valid"]?.jsonPrimitive?.booleanOrNull ?: false
                if (!valid) {
                    return@executeWithTlsRetry ApiResult.Failure("Invalid token", isAuthError = true)
                }
                val username = root["user_name"]?.jsonPrimitive?.content.orEmpty()
                ApiResult.Success(username)
            }
        }
    }

    suspend fun submitNowPlaying(
        credentials: ListenBrainzCredentials,
        track: TrackInfo,
    ): ApiResult<Unit> = submitListen(
        credentials = credentials,
        listenType = "playing_now",
        track = track,
        startedAtEpochSec = null,
    )

    suspend fun scrobble(
        credentials: ListenBrainzCredentials,
        track: TrackInfo,
        startedAtEpochSec: Long,
    ): ApiResult<Unit> = submitListen(
        credentials = credentials,
        listenType = "single",
        track = track,
        startedAtEpochSec = startedAtEpochSec,
    )

    private suspend fun submitListen(
        credentials: ListenBrainzCredentials,
        listenType: String,
        track: TrackInfo,
        startedAtEpochSec: Long?,
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val payload = buildJsonObject {
            put("listen_type", listenType)
            putJsonArray("payload") {
                addJsonObject {
                    if (startedAtEpochSec != null) {
                        put("listened_at", startedAtEpochSec)
                    }
                    putJsonObject("track_metadata") {
                        put("artist_name", track.artist)
                        put("track_name", track.title)
                        if (track.album.isNotBlank()) {
                            put("release_name", track.album)
                        }
                        putJsonObject("additional_info") {
                            put("submission_client", "NewNet Android")
                            put("submission_client_version", "1.0.0")
                            if (track.durationMs > 0L) {
                                put("duration_ms", track.durationMs)
                            }
                        }
                    }
                }
            }
        }.toString()

        executeWithTlsRetry { forceFreshConnection ->
            val builder = Request.Builder()
                .url("$BASE_URL/1/submit-listens")
                .header("Authorization", "Token ${credentials.token}")
                .header("User-Agent", USER_AGENT)
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            if (forceFreshConnection) builder.header("Connection", "close")
            httpClient.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val isAuth = response.code == 401 || response.code == 403
                    return@executeWithTlsRetry ApiResult.Failure("HTTP ${response.code}", isAuthError = isAuth)
                }
                ApiResult.Success(Unit)
            }
        }
    }

    /**
     * api.listenbrainz.org intermittently serves a mismatched *.musicbrainz.org certificate
     * on one of its backend nodes behind load balancing. Keep strict TLS verification enabled
     * and retry on a fresh connection so we land on a healthy node without weakening security.
     */
    private suspend fun <T> executeWithTlsRetry(
        block: (forceFreshConnection: Boolean) -> ApiResult<T>,
    ): ApiResult<T> {
        var lastError: Exception? = null
        repeat(MAX_TLS_ATTEMPTS) { attempt ->
            try {
                return block(attempt > 0)
            } catch (e: SSLException) {
                lastError = e
                httpClient.connectionPool.evictAll()
                if (attempt < MAX_TLS_ATTEMPTS - 1) {
                    delay(200L * (attempt + 1))
                }
            } catch (e: Exception) {
                return ApiResult.Failure(e.message ?: "Network error")
            }
        }
        val msg = if (lastError is SSLException) {
            "ListenBrainz server certificate mismatch — please retry"
        } else {
            lastError?.message ?: "Network error"
        }
        return ApiResult.Failure(msg)
    }

    companion object {
        private const val BASE_URL = "https://api.listenbrainz.org"
        private const val USER_AGENT = "NewNet-Android/1.0"
        private const val MAX_TLS_ATTEMPTS = 5
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
