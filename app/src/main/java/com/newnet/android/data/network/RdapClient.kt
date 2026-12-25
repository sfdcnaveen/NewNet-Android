package com.newnet.android.data.network

import com.newnet.android.core.network.RdapModels
import com.newnet.android.core.network.RdapResult
import com.newnet.android.core.network.SubnetCalculator
import com.newnet.android.core.network.PingModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Queries domain and IP registration records over HTTPS JSON via rdap.org (no cleartext port-43 WHOIS).
 */
class RdapClient(
    private val httpClient: OkHttpClient = HttpClientProvider.client,
) {
    suspend fun lookup(rawQuery: String): Result<RdapResult> = withContext(Dispatchers.IO) {
        val (query, url) = RdapModels.buildRdapUrl(rawQuery)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid domain or IP"))
        val isIp = SubnetCalculator.parseIpv4(query) != null || PingModels.isIpv6Literal(query)

        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/rdap+json, application/json")
                .header("User-Agent", "NewNet-Android")
                .get()
                .build()

            httpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val body = response.body.string()
                RdapModels.parse(body, query, isIp)
                    ?: throw IOException("Invalid RDAP response")
            }
        }
    }
}
