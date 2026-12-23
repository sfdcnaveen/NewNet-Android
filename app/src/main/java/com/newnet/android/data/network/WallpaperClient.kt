package com.newnet.android.data.network

import com.newnet.android.core.download.UrlValidator
import com.newnet.android.core.wallpaper.WallpaperPage
import com.newnet.android.core.wallpaper.WallpaperUrlBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class WallpaperClient(
    private val httpClient: OkHttpClient = HttpClientProvider.client,
) {
    suspend fun fetchPage(offset: Int, limit: Int = PAGE_SIZE): Result<WallpaperPage> =
        withContext(Dispatchers.IO) {
            val url = WallpaperUrlBuilder.buildPageUrl(offset, limit)
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()

            runCatching {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    val body = response.body.string()
                    WallpaperUrlBuilder.parsePage(body) ?: throw IOException("Invalid wallpaper response")
                }
            }
        }

    suspend fun downloadBytes(url: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (!UrlValidator.isValidHttpsUrl(url)) {
            return@withContext Result.failure(IllegalArgumentException("Only HTTPS URLs are allowed"))
        }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                response.body.bytes()
            }
        }
    }

    companion object {
        const val PAGE_SIZE = 30
        private const val USER_AGENT = "NewNet-Android/1.0"
    }
}
