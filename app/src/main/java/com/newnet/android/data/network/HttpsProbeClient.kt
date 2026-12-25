package com.newnet.android.data.network

import com.newnet.android.core.network.HttpProbeResult
import com.newnet.android.core.network.TlsAndHttpModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * HTTPS-only reachability and response-header probe.
 * Respects cleartextTrafficPermitted="false" and never downloads large bodies.
 */
class HttpsProbeClient(
    private val baseClient: OkHttpClient = HttpClientProvider.client,
) {
    private val probeClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun probe(rawUrl: String): Result<HttpProbeResult> = withContext(Dispatchers.IO) {
        val url = TlsAndHttpModels.normalizeHttpsUrl(rawUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid URL or domain"))

        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Cache-Control", "no-store")
                .header("User-Agent", "NewNet-Android")
                .get()
                .build()

            val startNs = System.nanoTime()
            probeClient.newCall(req).execute().use { response ->
                val ttfbMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                val redirects = countRedirects(response)
                // Consume only headers + tiny snippet to avoid pulling big pages
                runCatching { response.body.source().request(2048) }
                val totalMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(ttfbMs)

                val interestingHeaders = listOf(
                    "server",
                    "content-type",
                    "cache-control",
                    "cf-ray",
                    "strict-transport-security",
                    "x-frame-options",
                    "content-security-policy",
                    "alt-svc",
                )
                val headers = interestingHeaders.mapNotNull { key ->
                    response.header(key)?.takeIf { it.isNotBlank() }?.let { key to it.take(120) }
                }

                HttpProbeResult(
                    url = url,
                    finalUrl = response.request.url.toString(),
                    statusCode = response.code,
                    statusMessage = response.message.ifBlank { "HTTP ${response.code}" },
                    ttfbMs = ttfbMs,
                    totalMs = totalMs,
                    protocol = response.protocol.toString().uppercase(),
                    redirects = redirects,
                    keyHeaders = headers,
                )
            }
        }
    }

    private fun countRedirects(response: okhttp3.Response): Int {
        var count = 0
        var prev = response.priorResponse
        while (prev != null) {
            count++
            prev = prev.priorResponse
        }
        return count
    }
}
