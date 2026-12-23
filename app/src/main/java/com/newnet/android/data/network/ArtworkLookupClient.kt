package com.newnet.android.data.network

import android.util.LruCache
import com.newnet.android.core.download.UrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Fetches high-resolution HTTPS album artwork via the iTunes Search API when
 * a player's MediaMetadata does not supply artwork.
 */
class ArtworkLookupClient(
    private val httpClient: OkHttpClient = HttpClientProvider.client,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val cache = LruCache<String, String>(100)

    suspend fun findArtworkUrl(artist: String, title: String, album: String = ""): String? {
        val key = "${artist.trim().lowercase()}::${title.trim().lowercase()}::${album.trim().lowercase()}"
        cache.get(key)?.let { return it.ifEmpty { null } }

        return withContext(Dispatchers.IO) {
            val term = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
            if (term.isBlank()) return@withContext null

            val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
                .addQueryParameter("term", term)
                .addQueryParameter("entity", "song")
                .addQueryParameter("limit", "3")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "NewNet-Android/1.0")
                .get()
                .build()

            val resolved = runCatching {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body.string()
                    val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray
                        ?: return@use null
                    val first = results.firstOrNull()?.jsonObject ?: return@use null
                    val rawArt = first["artworkUrl100"]?.jsonPrimitive?.content ?: return@use null
                    val hiRes = rawArt.replace("100x100bb", "600x600bb")
                    if (UrlValidator.isValidHttpsUrl(hiRes)) hiRes else null
                }
            }.getOrNull()

            cache.put(key, resolved.orEmpty())
            resolved
        }
    }
}
