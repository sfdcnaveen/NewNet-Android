package com.newnet.android.data.network

import com.newnet.android.core.scrobble.LastFmSigner
import com.newnet.android.core.scrobble.TrackInfo
import com.newnet.android.data.local.LastFmCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Failure(val message: String, val isAuthError: Boolean = false) : ApiResult<Nothing>()
}

data class LastFmSession(
    val sessionKey: String,
    val username: String,
)

class LastFmClient(
    private val httpClient: OkHttpClient = HttpClientProvider.client,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    /**
     * Step 1 of Last.fm web authentication (requires only API Key + API Secret, no password).
     */
    suspend fun getAuthToken(
        apiKey: String,
        apiSecret: String,
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        val params = linkedMapOf(
            "method" to "auth.getToken",
            "api_key" to apiKey.trim(),
        )
        val request = Request.Builder()
            .url(ENDPOINT)
            .post(signedFormBody(params, apiSecret.trim()))
            .header("User-Agent", USER_AGENT)
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val text = response.body.string()
                val root = json.parseToJsonElement(text).jsonObject
                val errorCode = root["error"]?.jsonPrimitive?.content?.toIntOrNull()
                if (errorCode != null) {
                    val msg = root["message"]?.jsonPrimitive?.content ?: "Last.fm error $errorCode"
                    return@withContext ApiResult.Failure(msg, isAuthError = errorCode in setOf(4, 10, 13))
                }
                if (!response.isSuccessful) {
                    return@withContext ApiResult.Failure("HTTP ${response.code}")
                }
                val token = root["token"]?.jsonPrimitive?.content.orEmpty()
                if (token.isBlank()) ApiResult.Failure("Missing auth token") else ApiResult.Success(token)
            }
        }.getOrElse { ApiResult.Failure(it.message ?: "Network error") }
    }

    /**
     * Step 2 of Last.fm web authentication after user approves the token in their browser.
     */
    suspend fun exchangeTokenForSession(
        apiKey: String,
        apiSecret: String,
        token: String,
    ): ApiResult<LastFmSession> = withContext(Dispatchers.IO) {
        val params = linkedMapOf(
            "method" to "auth.getSession",
            "api_key" to apiKey.trim(),
            "token" to token.trim(),
        )
        val request = Request.Builder()
            .url(ENDPOINT)
            .post(signedFormBody(params, apiSecret.trim()))
            .header("User-Agent", USER_AGENT)
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val text = response.body.string()
                val root = json.parseToJsonElement(text).jsonObject
                val errorCode = root["error"]?.jsonPrimitive?.content?.toIntOrNull()
                if (errorCode != null) {
                    val msg = root["message"]?.jsonPrimitive?.content ?: "Last.fm error $errorCode"
                    return@withContext ApiResult.Failure(msg, isAuthError = errorCode in setOf(4, 9, 10, 13, 14))
                }
                if (!response.isSuccessful) {
                    return@withContext ApiResult.Failure("HTTP ${response.code}")
                }
                val sessionObj = root["session"]?.jsonObject
                    ?: return@withContext ApiResult.Failure("Invalid Last.fm response")
                val key = sessionObj["key"]?.jsonPrimitive?.content.orEmpty()
                val name = sessionObj["name"]?.jsonPrimitive?.content.orEmpty()
                if (key.isBlank()) ApiResult.Failure("Missing session key") else ApiResult.Success(LastFmSession(key, name))
            }
        }.getOrElse { ApiResult.Failure(it.message ?: "Network error") }
    }

    fun buildAuthorizationUrl(apiKey: String, token: String): String {
        val encKey = java.net.URLEncoder.encode(apiKey.trim(), Charsets.UTF_8.name())
        val encToken = java.net.URLEncoder.encode(token.trim(), Charsets.UTF_8.name())
        return "https://www.last.fm/api/auth/?api_key=$encKey&token=$encToken"
    }

    suspend fun createMobileSession(
        apiKey: String,
        apiSecret: String,
        username: String,
        password: String,
    ): ApiResult<LastFmSession> = withContext(Dispatchers.IO) {
        val params = linkedMapOf(
            "method" to "auth.getMobileSession",
            "api_key" to apiKey.trim(),
            "username" to username.trim(),
            "password" to password,
        )
        val body = signedFormBody(params, apiSecret.trim())
        val request = Request.Builder()
            .url(ENDPOINT)
            .post(body)
            .header("User-Agent", USER_AGENT)
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                val text = response.body.string()
                val root = json.parseToJsonElement(text).jsonObject
                val errorCode = root["error"]?.jsonPrimitive?.content?.toIntOrNull()
                if (errorCode != null) {
                    val msg = root["message"]?.jsonPrimitive?.content ?: "Last.fm error $errorCode"
                    return@withContext ApiResult.Failure(msg, isAuthError = errorCode in setOf(4, 9, 10, 13))
                }
                if (!response.isSuccessful) {
                    return@withContext ApiResult.Failure("HTTP ${response.code}")
                }
                val sessionObj = root["session"]?.jsonObject
                    ?: return@withContext ApiResult.Failure("Invalid Last.fm response")
                val key = sessionObj["key"]?.jsonPrimitive?.content.orEmpty()
                val name = sessionObj["name"]?.jsonPrimitive?.content ?: username.trim()
                if (key.isBlank()) {
                    ApiResult.Failure("Missing session key")
                } else {
                    ApiResult.Success(LastFmSession(key, name))
                }
            }
        }.getOrElse { ApiResult.Failure(it.message ?: "Network error") }
    }

    suspend fun updateNowPlaying(
        credentials: LastFmCredentials,
        track: TrackInfo,
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val params = linkedMapOf(
            "method" to "track.updateNowPlaying",
            "api_key" to credentials.apiKey,
            "sk" to credentials.sessionKey,
            "artist" to track.artist,
            "track" to track.title,
        )
        if (track.album.isNotBlank()) params["album"] = track.album
        if (track.durationMs > 0L) params["duration"] = (track.durationMs / 1000L).toString()

        executeSignedPost(params, credentials.apiSecret)
    }

    suspend fun scrobble(
        credentials: LastFmCredentials,
        track: TrackInfo,
        startedAtEpochSec: Long,
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val params = linkedMapOf(
            "method" to "track.scrobble",
            "api_key" to credentials.apiKey,
            "sk" to credentials.sessionKey,
            "artist" to track.artist,
            "track" to track.title,
            "timestamp" to startedAtEpochSec.toString(),
        )
        if (track.album.isNotBlank()) params["album"] = track.album
        if (track.durationMs > 0L) params["duration"] = (track.durationMs / 1000L).toString()

        executeSignedPost(params, credentials.apiSecret)
    }

    private fun executeSignedPost(
        params: Map<String, String>,
        apiSecret: String,
    ): ApiResult<Unit> {
        val request = Request.Builder()
            .url(ENDPOINT)
            .post(signedFormBody(params, apiSecret))
            .header("User-Agent", USER_AGENT)
            .build()

        return runCatching {
            httpClient.newCall(request).execute().use { response ->
                val text = response.body.string()
                val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                val errorCode = root?.get("error")?.jsonPrimitive?.content?.toIntOrNull()
                if (errorCode != null) {
                    val msg = root["message"]?.jsonPrimitive?.content ?: "Last.fm error $errorCode"
                    return ApiResult.Failure(msg, isAuthError = errorCode in setOf(4, 9, 10, 13))
                }
                if (!response.isSuccessful) {
                    return ApiResult.Failure("HTTP ${response.code}")
                }
                ApiResult.Success(Unit)
            }
        }.getOrElse { ApiResult.Failure(it.message ?: "Network error") }
    }

    private fun signedFormBody(params: Map<String, String>, apiSecret: String): FormBody {
        val signature = LastFmSigner.sign(params, apiSecret)
        val builder = FormBody.Builder()
        params.forEach { (k, v) -> builder.add(k, v) }
        builder.add("api_sig", signature)
        builder.add("format", "json")
        return builder.build()
    }

    companion object {
        private const val ENDPOINT = "https://ws.audioscrobbler.com/2.0/"
        private const val USER_AGENT = "NewNet-Android/1.0"
    }
}
