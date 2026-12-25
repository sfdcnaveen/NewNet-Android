package com.newnet.android.core.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    @SerialName("browser_download_url") val downloadUrl: String = "",
    val size: Long = 0L,
)

@Serializable
data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList(),
)

data class AvailableAppUpdate(
    val versionTag: String,
    val displayTitle: String,
    val releaseNotes: String = "",
    val apkUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val releasePageUrl: String,
)

/**
 * Pure Kotlin helper for checking GitHub Releases against the installed app version
 * and validating APK download URLs strictly to official GitHub HTTPS hosts.
 */
object AppUpdateChecker {

    const val DEFAULT_OWNER = "sfdcnaveen"
    const val DEFAULT_REPO = "NewNet-Android"
    const val LATEST_RELEASE_API_URL =
        "https://api.github.com/repos/$DEFAULT_OWNER/$DEFAULT_REPO/releases/latest"

    private val trustedAssetHosts = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun isTrustedUpdateUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        return runCatching {
            val uri = URI(trimmed)
            uri.scheme?.equals("https", ignoreCase = true) == true &&
                uri.userInfo.isNullOrEmpty() &&
                uri.host?.lowercase().orEmpty() in trustedAssetHosts
        }.getOrDefault(false)
    }

    /**
     * Parses a GitHub Releases `/releases/latest` payload and returns an [AvailableAppUpdate]
     * only when the release is non-draft, non-prerelease, and strictly newer than [currentVersion].
     */
    fun parseAndCompare(
        rawJson: String,
        currentVersion: String,
        preferredAbis: List<String> = listOf("arm64-v8a", "armeabi-v7a"),
    ): AvailableAppUpdate? {
        if (rawJson.isBlank()) return null
        val release = runCatching { json.decodeFromString<GitHubReleaseResponse>(rawJson) }.getOrNull()
            ?: return null
        if (release.draft || release.prerelease || release.tagName.isBlank()) return null
        if (!isNewerVersion(release.tagName, currentVersion)) return null

        val apkAssets = release.assets.filter {
            val lower = it.name.lowercase()
            lower.endsWith(".apk") && !lower.contains("unsigned") && isTrustedUpdateUrl(it.downloadUrl)
        }
        val preferredApk = apkAssets.firstOrNull { it.name.lowercase().contains("-github") }
            ?: preferredAbis.firstNotNullOfOrNull { abi ->
                val token = abi.lowercase()
                apkAssets.firstOrNull { asset ->
                    val lower = asset.name.lowercase()
                    lower.contains(token) || (token == "arm64-v8a" && lower.contains("arm64"))
                }
            }
            ?: apkAssets.firstOrNull { it.name.lowercase().contains("universal") }
            ?: apkAssets.firstOrNull()

        val pageUrl = release.htmlUrl.takeIf { isTrustedUpdateUrl(it) }
            ?: "https://github.com/$DEFAULT_OWNER/$DEFAULT_REPO/releases/latest"

        return AvailableAppUpdate(
            versionTag = release.tagName.trim(),
            displayTitle = release.name.ifBlank { release.tagName }.trim(),
            releaseNotes = formatReleaseNotes(release.body),
            apkUrl = preferredApk?.downloadUrl,
            apkFileName = preferredApk?.name,
            apkSizeBytes = preferredApk?.size ?: 0L,
            releasePageUrl = pageUrl,
        )
    }

    /**
     * Cleans GitHub Markdown release notes into concise plain-text lines for the in-app update dialog.
     */
    fun formatReleaseNotes(rawBody: String, maxChars: Int = 1200): String {
        if (rawBody.isBlank()) return ""
        val cleaned = rawBody
            .replace("\r\n", "\n")
            .lineSequence()
            .map { line ->
                line.trim()
                    .replace(Regex("""^#{1,6}\s+"""), "")
                    .replace(Regex("""^[-*]\s+"""), "• ")
                    .replace("**", "")
                    .replace("`", "")
            }
            .filter { it.isNotBlank() }
            .joinToString("\n")
        return if (cleaned.length <= maxChars) cleaned else cleaned.take(maxChars - 1).trimEnd() + "…"
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format(java.util.Locale.US, "%.1f MB", mb)
        else "${bytes / 1024L} KB"
    }

    /**
     * Compares numeric semver-style versions (e.g. "v1.0.1" > "1.0.0-debug", "1.2" > "1.1.9").
     */
    fun isNewerVersion(candidateTag: String, currentVersion: String): Boolean {
        val candidate = parseVersionParts(candidateTag)
        val current = parseVersionParts(currentVersion)
        if (candidate.isEmpty()) return false
        val maxLen = maxOf(candidate.size, current.size)
        for (i in 0 until maxLen) {
            val c = candidate.getOrElse(i) { 0 }
            val cur = current.getOrElse(i) { 0 }
            if (c != cur) return c > cur
        }
        return false
    }

    fun normalizeVersionLabel(raw: String): String {
        val stripped = raw.trim().removePrefix("v").removePrefix("V")
        return if (stripped.isBlank()) raw.trim() else "v$stripped"
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val clean = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (clean.isBlank()) return emptyList()
        return clean.split('.').mapNotNull { it.toIntOrNull() }
    }
}
