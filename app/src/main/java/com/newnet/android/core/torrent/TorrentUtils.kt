package com.newnet.android.core.torrent

import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Pure Kotlin helpers for validating magnet links, extracting info hashes / names,
 * and formatting live torrent metrics in plain English.
 */
object TorrentUtils {

    private val hexHashRegex = Regex("""^[0-9a-fA-F]{40}$""")
    private val v2HashRegex = Regex("""^[0-9a-fA-F]{64}$""")
    private val base32HashRegex = Regex("""^[A-Za-z2-7]{32}$""")
    private val magnetExtractRegex = Regex("""magnet:\?[^\s<>"']+""", RegexOption.IGNORE_CASE)

    val DEFAULT_TRACKERS: List<String> = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://open.tracker.cl:1337/announce",
        "udp://tracker.dler.org:6969/announce",
        "udp://exodus.desync.com:6969/announce",
    )

    fun isMagnetUri(raw: String): Boolean {
        val clean = raw.trim()
        if (!clean.startsWith("magnet:?", ignoreCase = true)) return false
        return extractMagnetHash(clean) != null || clean.contains("xt=urn:btmh:", ignoreCase = true)
    }

    fun extractFirstMagnetUri(rawText: String): String? {
        val match = magnetExtractRegex.find(rawText)?.value ?: return null
        val cleaned = match.trimEnd('.', ',', ';', ')', ']')
        return cleaned.takeIf { isMagnetUri(it) }
    }

    /**
     * Extracts the 40-char lowercase hex SHA-1 info hash from a magnet URI's `xt=urn:btih:...`.
     * Converts 32-char Base32 hashes automatically.
     */
    fun extractMagnetHash(magnetUri: String): String? {
        val query = magnetUri.trim().substringAfter("magnet:?", missingDelimiterValue = "")
        if (query.isEmpty()) return null
        for (part in query.split('&')) {
            if (!part.startsWith("xt=", ignoreCase = true)) continue
            val value = part.substring(3)
            val btihPrefix = "urn:btih:"
            val idx = value.indexOf(btihPrefix, ignoreCase = true)
            if (idx >= 0) {
                val rawHash = value.substring(idx + btihPrefix.length).trim()
                if (hexHashRegex.matches(rawHash)) return rawHash.lowercase(Locale.US)
                if (base32HashRegex.matches(rawHash)) return base32ToHex(rawHash)
            }
            val btmhPrefix = "urn:btmh:1220"
            val idx2 = value.indexOf(btmhPrefix, ignoreCase = true)
            if (idx2 >= 0) {
                val rawV2 = value.substring(idx2 + btmhPrefix.length).trim()
                if (v2HashRegex.matches(rawV2)) return rawV2.take(40).lowercase(Locale.US)
            }
        }
        return null
    }

    fun extractMagnetDisplayName(magnetUri: String): String? {
        val query = magnetUri.trim().substringAfter("magnet:?", missingDelimiterValue = "")
        if (query.isEmpty()) return null
        for (part in query.split('&')) {
            if (!part.startsWith("dn=", ignoreCase = true)) continue
            val raw = part.substring(3)
            val decoded = runCatching {
                URLDecoder.decode(raw, StandardCharsets.UTF_8.name())
            }.getOrDefault(raw).trim()
            if (decoded.isNotEmpty()) return decoded
        }
        return null
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 B/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatEta(remainingBytes: Long, downloadRateBps: Long): String {
        if (remainingBytes <= 0L) return "Done"
        if (downloadRateBps <= 0L) return "∞"
        val totalSec = (remainingBytes / downloadRateBps).coerceAtLeast(1L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return when {
            hours > 0L -> "${hours}h ${mins}m"
            mins > 0L -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    fun stateLabel(status: String): String = when (status.uppercase(Locale.US)) {
        "METADATA" -> "Getting info…"
        "QUEUED" -> "Queued"
        "CHECKING" -> "Checking…"
        "DOWNLOADING" -> "Downloading"
        "SEEDING" -> "Seeding"
        "PAUSED" -> "Paused"
        "COMPLETED" -> "Saved"
        "ERROR" -> "Error"
        else -> status
    }

    private fun base32ToHex(base32: String): String? {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        var buffer = 0
        var bitsLeft = 0
        val out = StringBuilder(40)
        for (ch in base32.uppercase(Locale.US)) {
            val valIdx = alphabet.indexOf(ch)
            if (valIdx < 0) return null
            buffer = (buffer shl 5) or valIdx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                val b = (buffer shr bitsLeft) and 0xFF
                out.append(String.format(Locale.US, "%02x", b))
            }
        }
        return if (out.length == 40) out.toString() else null
    }
}
