package com.newnet.android.core.network

enum class PortalStatus(val label: String) {
    UNKNOWN("Not checked"),
    REAL_INTERNET("Internet OK"),
    CAPTIVE_PORTAL("Login portal"),
    NO_INTERNET("No internet"),
}

data class ConnectionInfo(
    val isConnected: Boolean = false,
    val transport: String = "Offline",
    val localIpv4: String? = null,
    val ipv4PrefixLength: Int? = null,
    val localIpv6: String? = null,
    val ipv6LinkLocal: String? = null,
    val gateway: String? = null,
    val dnsServers: List<String> = emptyList(),
    val linkSpeedMbps: Int? = null,
    val frequencyMhz: Int? = null,
    val signalDbm: Int? = null,
    val wifiStandard: Int? = null,
    val downstreamBandwidthKbps: Int? = null,
    val upstreamBandwidthKbps: Int? = null,
    val isMetered: Boolean = false,
    val isCaptivePortal: Boolean = false,
    val isVpnActive: Boolean = false,
    val publicIp: String? = null,
    val edgePop: String? = null,
    val countryCode: String? = null,
)

data class TraceInfo(
    val ip: String? = null,
    val colo: String? = null,
    val loc: String? = null,
)

/**
 * Pure Kotlin helpers for formatting network connection details, Wi-Fi standards,
 * CIDR subnet masks, Cloudflare trace text, and shareable speed test summaries.
 */
object ConnectionInfoFormatter {

    fun parseCloudflareTrace(body: String): TraceInfo {
        val map = mutableMapOf<String, String>()
        body.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase()
                val value = line.substring(idx + 1).trim()
                if (value.isNotEmpty()) map[key] = value
            }
        }
        return TraceInfo(
            ip = map["ip"],
            colo = map["colo"],
            loc = map["loc"],
        )
    }

    fun formatFrequencyBand(frequencyMhz: Int?): String? {
        if (frequencyMhz == null || frequencyMhz <= 0) return null
        return when {
            frequencyMhz in 2400..2500 -> "2.4 GHz"
            frequencyMhz in 4900..5900 -> "5 GHz"
            frequencyMhz in 5925..7125 -> "6 GHz"
            else -> "$frequencyMhz MHz"
        }
    }

    fun formatSignalStrength(rssiDbm: Int?): String? {
        if (rssiDbm == null || rssiDbm >= 0 || rssiDbm < -127) return null
        val quality = formatSignalQuality(rssiDbm) ?: return null
        return "$rssiDbm dBm · $quality"
    }

    fun formatSignalQuality(rssiDbm: Int?): String? {
        if (rssiDbm == null || rssiDbm >= 0 || rssiDbm < -127) return null
        return when {
            rssiDbm >= -55 -> "Excellent"
            rssiDbm >= -67 -> "Good"
            rssiDbm >= -75 -> "Fair"
            else -> "Weak"
        }
    }

    /** Maps Android WifiInfo.WIFI_STANDARD_* integer constants without importing framework classes. */
    fun formatWifiStandard(standard: Int?): String? = when (standard) {
        1 -> "Wi-Fi 1"
        2 -> "Wi-Fi 2"
        3 -> "Wi-Fi 3"
        4 -> "Wi-Fi 4"
        5 -> "Wi-Fi 5"
        6 -> "Wi-Fi 6"
        7 -> "Wi-Fi 6E"
        8 -> "Wi-Fi 7"
        else -> null
    }

    fun computeSubnetMask(prefixLength: Int?): String? {
        if (prefixLength == null || prefixLength !in 0..32) return null
        val mask = if (prefixLength == 0) 0L else (0xFFFFFFFFL shl (32 - prefixLength)) and 0xFFFFFFFFL
        return "${(mask shr 24) and 0xFF}.${(mask shr 16) and 0xFF}.${(mask shr 8) and 0xFF}.${mask and 0xFF}"
    }

    fun formatBandwidthKbps(kbps: Int?): String? {
        if (kbps == null || kbps <= 0) return null
        return if (kbps >= 1_000_000) {
            String.format(java.util.Locale.US, "%.1f Gbps", kbps / 1_000_000.0)
        } else if (kbps >= 1_000) {
            "${kbps / 1_000} Mbps"
        } else {
            "$kbps Kbps"
        }
    }

    fun formatSpeedTestShareText(
        downloadMbps: Double,
        uploadMbps: Double,
        pingMs: Long,
        jitterMs: Long = 0L,
        loadedDownloadPingMs: Long = 0L,
        loadedUploadPingMs: Long = 0L,
        transport: String? = null,
        edgePop: String? = null,
    ): String = buildString {
        appendLine("NewNet Speed Test")
        appendLine("Download: ${SpeedFormatter.formatMbps(downloadMbps)} Mbps")
        appendLine("Upload: ${SpeedFormatter.formatMbps(uploadMbps)} Mbps")
        append("Ping: ${pingMs} ms")
        if (jitterMs > 0L) append(" (±${jitterMs} ms jitter)")
        appendLine()
        if (loadedDownloadPingMs > 0L || loadedUploadPingMs > 0L) {
            val downPart = if (loadedDownloadPingMs > 0L) "↓ ${loadedDownloadPingMs} ms" else null
            val upPart = if (loadedUploadPingMs > 0L) "↑ ${loadedUploadPingMs} ms" else null
            appendLine("Loaded Ping: ${listOfNotNull(downPart, upPart).joinToString(" · ")}")
        }
        val meta = listOfNotNull(
            transport?.takeIf { it.isNotBlank() && it != "Offline" },
            edgePop?.takeIf { it.isNotBlank() }?.let { "Edge $it" },
        )
        if (meta.isNotEmpty()) append(meta.joinToString(" · "))
    }.trimEnd()
}
