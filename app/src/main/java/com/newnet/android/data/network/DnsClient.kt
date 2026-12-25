package com.newnet.android.data.network

import com.newnet.android.core.network.DnsBenchmarkResult
import com.newnet.android.core.network.DnsHijackReport
import com.newnet.android.core.network.DnsLookupResult
import com.newnet.android.core.network.DnsModels
import com.newnet.android.core.network.DnsRecordType
import com.newnet.android.core.network.DnsResolverPreset
import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.core.network.SpeedTestStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress

/**
 * Pure HTTPS DNS-over-HTTPS (RFC 8484 & JSON) diagnostic client using the shared OkHttpClient.
 * Zero VPN, zero root, zero extra permissions.
 */
class DnsClient(
    private val httpClient: OkHttpClient = HttpClientProvider.client,
) {
    suspend fun benchmarkAll(
        resolvers: List<DnsResolverPreset> = DnsModels.PRESET_RESOLVERS,
    ): List<DnsBenchmarkResult> = coroutineScope {
        val wireQuery = DnsModels.buildWireQueryBase64Url("example.com", DnsRecordType.A.typeId)
        val results = resolvers.map { resolver ->
            async(Dispatchers.IO) {
                benchmarkOne(resolver, wireQuery)
            }
        }.awaitAll()
        results.sortedWith(
            compareBy<DnsBenchmarkResult> { it.latencyMs == null }
                .thenBy { it.latencyMs ?: Long.MAX_VALUE },
        )
    }

    private fun benchmarkOne(resolver: DnsResolverPreset, wireQueryBase64Url: String): DnsBenchmarkResult {
        val url = resolver.dohUrl.toHttpUrl().newBuilder()
            .addQueryParameter("dns", wireQueryBase64Url)
            .build()

        fun executeOnce(): Long {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-message")
                .header("Cache-Control", "no-store")
                .get()
                .build()
            val startNs = System.nanoTime()
            httpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                response.body.bytes()
            }
            return ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        }

        return runCatching {
            // Warm-up connection (DNS + TLS) discarded so we measure steady resolver RTT.
            executeOnce()
            val samples = List(3) { executeOnce() }
            DnsBenchmarkResult(
                resolver = resolver,
                latencyMs = SpeedTestStats.medianLong(samples),
            )
        }.getOrElse { err ->
            DnsBenchmarkResult(
                resolver = resolver,
                error = FriendlyNetworkError.from(err),
            )
        }
    }

    suspend fun lookupJson(
        domain: String,
        recordType: DnsRecordType,
        resolver: DnsResolverPreset = DnsModels.JSON_CAPABLE_RESOLVERS.first(),
    ): Result<DnsLookupResult> = withContext(Dispatchers.IO) {
        val normalized = DnsModels.normalizeDomain(domain)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid domain"))
        val jsonBase = resolver.jsonUrl
            ?: return@withContext Result.failure(IllegalArgumentException("Resolver does not support JSON lookup"))

        val url = jsonBase.toHttpUrl().newBuilder()
            .addQueryParameter("name", normalized)
            .addQueryParameter("type", recordType.label)
            .build()

        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-json")
            .header("Cache-Control", "no-store")
            .get()
            .build()

        runCatching {
            val startNs = System.nanoTime()
            val body = httpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                response.body.string()
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            DnsModels.parseJsonLookup(body, normalized, recordType, resolver.name, elapsedMs)
        }
    }

    suspend fun checkHijack(domain: String = "example.com"): Result<DnsHijackReport> = withContext(Dispatchers.IO) {
        val normalized = DnsModels.normalizeDomain(domain)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid domain"))

        val dohResult = lookupJson(normalized, DnsRecordType.A, DnsModels.JSON_CAPABLE_RESOLVERS.first())
            .getOrElse { return@withContext Result.failure(it) }
        val dohIps = dohResult.records
            .filter { it.typeLabel == "A" || it.typeLabel == "AAAA" }
            .map { it.data }

        val systemIps = runCatching {
            InetAddress.getAllByName(normalized).mapNotNull { it.hostAddress }
        }.getOrDefault(emptyList())

        Result.success(DnsModels.compareSystemVsDoh(normalized, systemIps, dohIps))
    }
}
