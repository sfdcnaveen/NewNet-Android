package com.newnet.android.core.download

import java.net.URI

/**
 * Strict HTTPS-only URL validator used for downloader input, artwork lookups, and API calls.
 * Blocks non-HTTPS schemes, credentials in URLs, localhost, and private/link-local IP ranges.
 */
object UrlValidator {

    private val privateHostPatterns = listOf(
        Regex("""^localhost$""", RegexOption.IGNORE_CASE),
        Regex("""^127\.\d+\.\d+\.\d+$"""),
        Regex("""^10\.\d+\.\d+\.\d+$"""),
        Regex("""^192\.168\.\d+\.\d+$"""),
        Regex("""^172\.(1[6-9]|2\d|3[0-1])\.\d+\.\d+$"""),
        Regex("""^169\.254\.\d+\.\d+$"""),
        Regex("""^0\.0\.0\.0$"""),
        Regex("""^\[?::1\]?$"""),
        Regex("""^\[?fe80:.*\]?$""", RegexOption.IGNORE_CASE),
    )

    private val urlExtractRegex = Regex("""https://[^\s<>"'()]+""", RegexOption.IGNORE_CASE)

    fun extractFirstHttpsUrl(sharedText: String): String? {
        val candidate = urlExtractRegex.find(sharedText)?.value ?: return null
        val cleaned = candidate.trimEnd('.', ',', ';', '!', '?', ')', ']')
        return if (isValidHttpsUrl(cleaned)) cleaned else null
    }

    fun isValidHttpsUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "https") return false
            if (!uri.rawUserInfo.isNullOrEmpty()) return false
            val host = uri.host?.lowercase()?.trim() ?: return false
            if (host.isEmpty() || !host.contains('.')) return false
            if (privateHostPatterns.any { it.matches(host) }) return false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isTrustedUpdateChannel(channel: String): Boolean {
        return channel in setOf("stable", "nightly")
    }
}
