package com.newnet.android.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.Base64

data class DnsResolverPreset(
    val id: String,
    val name: String,
    val host: String,
    val dohUrl: String,
    val jsonUrl: String? = null,
    val privateDnsHostname: String? = null,
)

enum class DnsRecordType(val label: String, val typeId: Int, val shortMeaning: String) {
    A("A", 1, "IPv4"),
    AAAA("AAAA", 28, "IPv6"),
    CNAME("CNAME", 5, "Alias"),
    MX("MX", 15, "Mail"),
    TXT("TXT", 16, "Text"),
    NS("NS", 2, "Nameserver"),
    SOA("SOA", 6, "Admin"),
}

data class DnsBenchmarkResult(
    val resolver: DnsResolverPreset,
    val latencyMs: Long? = null,
    val error: String? = null,
)

@Serializable
data class DohJsonAnswer(
    val name: String = "",
    val type: Int = 0,
    @SerialName("TTL") val ttl: Long = 0L,
    val data: String = "",
)

@Serializable
data class DohJsonResponse(
    @SerialName("Status") val status: Int = 0,
    @SerialName("AD") val ad: Boolean = false,
    @SerialName("Answer") val answer: List<DohJsonAnswer> = emptyList(),
)

data class DnsLookupRecord(
    val name: String,
    val typeLabel: String,
    val ttlSec: Long,
    val data: String,
)

data class DnsLookupResult(
    val domain: String,
    val recordType: DnsRecordType,
    val resolverName: String,
    val latencyMs: Long,
    val dnssecAuthenticated: Boolean,
    val rcode: Int,
    val records: List<DnsLookupRecord>,
)

enum class HijackStatus(val label: String) {
    CLEAN("Clean"),
    DIFFERENT_IPS("Different IPs"),
    INTERCEPTED("Intercepted"),
    UNKNOWN("Unavailable"),
}

data class DnsHijackReport(
    val domain: String,
    val status: HijackStatus,
    val systemIps: List<String>,
    val dohIps: List<String>,
)

/**
 * Pure Kotlin DNS helpers: resolver presets, domain validation, RFC 8484 wire query builder,
 * DoH JSON response parser, and system-vs-DoH hijack comparison.
 */
object DnsModels {

    val PRESET_RESOLVERS: List<DnsResolverPreset> = listOf(
        DnsResolverPreset(
            id = "cloudflare",
            name = "Cloudflare",
            host = "cloudflare-dns.com",
            dohUrl = "https://cloudflare-dns.com/dns-query",
            jsonUrl = "https://cloudflare-dns.com/dns-query",
            privateDnsHostname = "1dot1dot1dot1.cloudflare-dns.com",
        ),
        DnsResolverPreset(
            id = "google",
            name = "Google",
            host = "dns.google",
            dohUrl = "https://dns.google/dns-query",
            jsonUrl = "https://dns.google/resolve",
            privateDnsHostname = "dns.google",
        ),
        DnsResolverPreset(
            id = "quad9",
            name = "Quad9",
            host = "dns.quad9.net",
            dohUrl = "https://dns.quad9.net/dns-query",
            jsonUrl = null,
            privateDnsHostname = "dns.quad9.net",
        ),
        DnsResolverPreset(
            id = "opendns",
            name = "OpenDNS",
            host = "doh.opendns.com",
            dohUrl = "https://doh.opendns.com/dns-query",
            jsonUrl = null,
            privateDnsHostname = null,
        ),
        DnsResolverPreset(
            id = "adguard",
            name = "AdGuard",
            host = "dns.adguard-dns.com",
            dohUrl = "https://dns.adguard-dns.com/dns-query",
            jsonUrl = "https://dns.adguard-dns.com/resolve",
            privateDnsHostname = "dns.adguard-dns.com",
        ),
    )

    val JSON_CAPABLE_RESOLVERS: List<DnsResolverPreset> = PRESET_RESOLVERS.filter { it.jsonUrl != null }

    private val domainRegex = Regex("""^(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z]{2,63}$""")
    private val json = Json { ignoreUnknownKeys = true }

    /** Strips scheme/path/whitespace and validates a plain DNS hostname. Returns null if invalid. */
    fun normalizeDomain(raw: String): String? {
        var cleaned = raw.trim().lowercase()
        cleaned = cleaned.removePrefix("https://").removePrefix("http://")
        cleaned = cleaned.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        cleaned = cleaned.trimEnd('.')
        return cleaned.takeIf { domainRegex.matches(it) }
    }

    /** Builds a minimal RFC 1035 / RFC 8484 DNS query packet encoded as URL-safe Base64 without padding. */
    fun buildWireQueryBase64Url(domain: String, typeId: Int = DnsRecordType.A.typeId): String {
        val normalized = normalizeDomain(domain) ?: error("Invalid domain")
        val out = ByteArrayOutputStream(64)
        // Header: ID=0, Flags=0x0100 (RD=1), QDCOUNT=1, AN/NS/AR=0
        out.write(byteArrayOf(0x00, 0x00, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        normalized.split('.').forEach { label ->
            val bytes = label.toByteArray(Charsets.US_ASCII)
            out.write(bytes.size)
            out.write(bytes)
        }
        out.write(0x00) // root terminator
        out.write(byteArrayOf(((typeId shr 8) and 0xFF).toByte(), (typeId and 0xFF).toByte()))
        out.write(byteArrayOf(0x00, 0x01)) // class IN
        return Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray())
    }

    fun typeLabelForId(typeId: Int): String =
        DnsRecordType.entries.firstOrNull { it.typeId == typeId }?.label ?: "TYPE$typeId"

    fun typeDisplayForLabel(typeLabel: String): String {
        val meaning = DnsRecordType.entries.firstOrNull { it.label == typeLabel }?.shortMeaning
        return if (meaning != null) "$typeLabel · $meaning" else typeLabel
    }

    fun parseJsonLookup(
        rawJson: String,
        domain: String,
        recordType: DnsRecordType,
        resolverName: String,
        latencyMs: Long,
    ): DnsLookupResult {
        val parsed = json.decodeFromString<DohJsonResponse>(rawJson)
        val records = parsed.answer.map { ans ->
            DnsLookupRecord(
                name = ans.name.trimEnd('.'),
                typeLabel = typeLabelForId(ans.type),
                ttlSec = ans.ttl,
                data = ans.data.trim(),
            )
        }
        return DnsLookupResult(
            domain = domain,
            recordType = recordType,
            resolverName = resolverName,
            latencyMs = latencyMs,
            dnssecAuthenticated = parsed.ad,
            rcode = parsed.status,
            records = records,
        )
    }

    fun isSinkholeIp(ip: String): Boolean {
        val clean = ip.trim().lowercase()
        return clean == "0.0.0.0" ||
            clean == "127.0.0.1" ||
            clean == "::" ||
            clean == "::1" ||
            clean.startsWith("10.") ||
            clean.startsWith("192.168.")
    }

    fun compareSystemVsDoh(
        domain: String,
        systemIps: List<String>,
        dohIps: List<String>,
    ): DnsHijackReport {
        val sysSet = systemIps.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val dohSet = dohIps.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()

        val status = when {
            dohSet.isEmpty() -> HijackStatus.UNKNOWN
            sysSet.isEmpty() && dohSet.isNotEmpty() -> HijackStatus.INTERCEPTED
            sysSet.any(::isSinkholeIp) && dohSet.none(::isSinkholeIp) -> HijackStatus.INTERCEPTED
            sysSet.intersect(dohSet).isNotEmpty() -> HijackStatus.CLEAN
            else -> HijackStatus.DIFFERENT_IPS
        }
        return DnsHijackReport(
            domain = domain,
            status = status,
            systemIps = sysSet.sorted(),
            dohIps = dohSet.sorted(),
        )
    }
}
