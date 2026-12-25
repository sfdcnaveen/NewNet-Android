package com.newnet.android.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

data class TlsCertSummary(
    val host: String,
    val port: Int,
    val protocol: String,
    val cipherSuite: String,
    val hostnameValid: Boolean,
    val subjectCn: String,
    val issuer: String,
    val validFromEpochMs: Long,
    val validUntilEpochMs: Long,
    val daysRemaining: Long,
    val sanList: List<String>,
    val chainLength: Int,
)

data class HttpProbeResult(
    val url: String,
    val finalUrl: String,
    val statusCode: Int,
    val statusMessage: String,
    val ttfbMs: Long,
    val totalMs: Long,
    val protocol: String,
    val redirects: Int,
    val keyHeaders: List<Pair<String, String>>,
)

@Serializable
data class SavedEndpoint(
    val id: String,
    val label: String,
    val url: String,
)

data class EndpointCheckStatus(
    val endpoint: SavedEndpoint,
    val statusCode: Int? = null,
    val latencyMs: Long? = null,
    val certDaysLeft: Long? = null,
    val error: String? = null,
    val checkedAtEpochMs: Long? = null,
)

/**
 * Pure Kotlin helpers for HTTPS-only URL validation, TLS expiry calculation,
 * and DataStore persistence of bookmarked HTTPS endpoints.
 */
object TlsAndHttpModels {

    const val MAX_SAVED_ENDPOINTS = 15
    private val json = Json { ignoreUnknownKeys = true }

    fun normalizeHttpsUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            else -> "https://$trimmed"
        }
        val withoutScheme = withScheme.substring(8)
        val hostPart = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        val normalizedHost = DnsModels.normalizeDomain(hostPart)
            ?: SubnetCalculator.parseIpv4(hostPart)?.let { hostPart }
            ?: return null
        val suffix = withoutScheme.substring(hostPart.length)
        return "https://$normalizedHost$suffix"
    }

    fun daysUntil(expiryEpochMs: Long, nowEpochMs: Long = System.currentTimeMillis()): Long =
        TimeUnit.MILLISECONDS.toDays(expiryEpochMs - nowEpochMs)

    fun extractCnOrFirstField(distinguishedName: String): String {
        val cnMatch = Regex("""(?:^|,\s*)CN=([^,]+)""", RegexOption.IGNORE_CASE).find(distinguishedName)
        if (cnMatch != null) return cnMatch.groupValues[1].trim()
        val oMatch = Regex("""(?:^|,\s*)O=([^,]+)""", RegexOption.IGNORE_CASE).find(distinguishedName)
        return oMatch?.groupValues?.get(1)?.trim() ?: distinguishedName.take(64)
    }

    fun decodeSavedEndpoints(rawJson: String): List<SavedEndpoint> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SavedEndpoint>>(rawJson).take(MAX_SAVED_ENDPOINTS)
        }.getOrDefault(emptyList())
    }

    fun encodeSavedEndpoints(items: List<SavedEndpoint>): String =
        json.encodeToString(items.take(MAX_SAVED_ENDPOINTS))

    fun isValidTarget(raw: String): Boolean = normalizeHttpsUrl(raw) != null

    fun parseHostAndPort(raw: String, defaultPort: Int = 443): Pair<String, Int>? {
        val cleaned = raw.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
        if (cleaned.isEmpty()) return null
        val host: String
        val port: Int
        if (cleaned.contains(':')) {
            val parts = cleaned.split(':')
            if (parts.size != 2) return null
            host = parts[0].trim().lowercase()
            port = parts[1].trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        } else {
            host = cleaned.trim().lowercase()
            port = defaultPort
        }
        val validHost = PingModels.normalizeHost(host) ?: return null
        return validHost to port
    }
}
