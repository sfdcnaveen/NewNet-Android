package com.newnet.android.core.network

import kotlin.math.roundToLong

enum class PingMethod(val label: String) {
    ICMP("ICMP"),
    TCP_443("TCP 443"),
}

data class PingSample(
    val seq: Int,
    val host: String,
    val latencyMs: Double?,
    val ttl: Int? = null,
    val method: PingMethod = PingMethod.ICMP,
    val error: String? = null,
)

data class PingSummary(
    val sent: Int,
    val received: Int,
    val lossPercent: Int,
    val minMs: Double?,
    val avgMs: Double?,
    val maxMs: Double?,
)

data class TracerouteHop(
    val hop: Int,
    val address: String?,
    val rttMs: Double?,
    val timedOut: Boolean,
)

/**
 * Pure Kotlin validation & output parsing for Ping and Traceroute.
 * Strictly blocks whitespace, shell metacharacters, and leading hyphens so ProcessBuilder stays safe.
 */
object PingModels {

    private val hostnameRegex = Regex("""^(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z0-9-]{2,63}$""")
    private val ipv6Regex = Regex("""^[0-9a-f:]{2,45}$""")
    private val timeRegex = Regex("""time[=<]\s*([0-9]+(?:\.[0-9]+)?)\s*ms""", RegexOption.IGNORE_CASE)
    private val ttlRegex = Regex("""ttl[=]\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val fromIpRegex = Regex("""from\s+([0-9a-fA-F:.]+)(?:\s|:|,|$)""", RegexOption.IGNORE_CASE)

    fun normalizeHost(raw: String): String? {
        var cleaned = raw.trim().lowercase()
        cleaned = cleaned.removePrefix("https://").removePrefix("http://")
        cleaned = cleaned.substringBefore('/').substringBefore('?').substringBefore('#')
        if (cleaned.startsWith('[') && cleaned.contains(']')) {
            cleaned = cleaned.substringAfter('[').substringBefore(']')
        } else if (cleaned.count { it == ':' } == 1) {
            cleaned = cleaned.substringBefore(':')
        }
        cleaned = cleaned.trimEnd('.')
        if (cleaned.isEmpty() || cleaned.startsWith('-')) return null
        return when {
            SubnetCalculator.parseIpv4(cleaned) != null -> cleaned
            hostnameRegex.matches(cleaned) -> cleaned
            cleaned.contains(':') && ipv6Regex.matches(cleaned) && !cleaned.startsWith("fe80:") -> cleaned
            else -> null
        }
    }

    fun isIpv6Literal(host: String): Boolean = host.contains(':') && ipv6Regex.matches(host.lowercase())

    fun parsePingLine(line: String, seq: Int, fallbackHost: String): PingSample? {
        val lower = line.lowercase()
        if ("bytes from" in lower) {
            val timeMs = timeRegex.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
            val ttl = ttlRegex.find(line)?.groupValues?.get(1)?.toIntOrNull()
            val fromIp = fromIpRegex.find(line)?.groupValues?.get(1) ?: fallbackHost
            return PingSample(
                seq = seq,
                host = fromIp,
                latencyMs = timeMs,
                ttl = ttl,
                method = PingMethod.ICMP,
            )
        }
        if ("time to live exceeded" in lower || "exceeded" in lower) {
            val fromIp = fromIpRegex.find(line)?.groupValues?.get(1)
            return PingSample(seq = seq, host = fromIp ?: "*", latencyMs = null, error = "TTL exceeded")
        }
        return null
    }

    fun parseHopFromPingOutput(output: String, hop: Int): TracerouteHop {
        for (line in output.lineSequence()) {
            val lower = line.lowercase()
            if ("bytes from" in lower || "time to live exceeded" in lower || "ttl exceeded" in lower) {
                val fromIp = fromIpRegex.find(line)?.groupValues?.get(1)?.trimEnd(':')
                val rtt = timeRegex.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
                return TracerouteHop(
                    hop = hop,
                    address = fromIp,
                    rttMs = rtt,
                    timedOut = fromIp == null,
                )
            }
        }
        return TracerouteHop(hop = hop, address = null, rttMs = null, timedOut = true)
    }

    fun summarize(samples: List<PingSample>): PingSummary {
        if (samples.isEmpty()) {
            return PingSummary(sent = 0, received = 0, lossPercent = 0, minMs = null, avgMs = null, maxMs = null)
        }
        val rtts = samples.mapNotNull { it.latencyMs }
        val sent = samples.size
        val received = rtts.size
        val loss = (((sent - received).toDouble() / sent.toDouble()) * 100.0).roundToLong().toInt()
        return PingSummary(
            sent = sent,
            received = received,
            lossPercent = loss.coerceIn(0, 100),
            minMs = rtts.minOrNull(),
            avgMs = if (rtts.isNotEmpty()) rtts.average() else null,
            maxMs = rtts.maxOrNull(),
        )
    }
}
