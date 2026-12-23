package com.newnet.android.core.download

import java.net.URI

/**
 * Pure Kotlin helpers for keeping download cards free of raw yt-dlp console jargon
 * and resolving instant preview thumbnails (e.g. YouTube) before metadata finishes loading.
 */
object DownloadStatusFormatter {

    private val youtubeIdRegex = Regex("""^[A-Za-z0-9_-]{6,20}$""")

    fun extractYouTubeVideoId(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val uri = URI(trimmed)
            val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
            val path = uri.path.orEmpty()
            val candidate = when {
                host == "youtu.be" -> path.trimStart('/').substringBefore('/')
                host == "youtube.com" || host == "music.youtube.com" || host == "youtube-nocookie.com" -> {
                    when {
                        path.startsWith("/watch") -> {
                            uri.rawQuery.orEmpty()
                                .split('&')
                                .firstOrNull { it.startsWith("v=") }
                                ?.removePrefix("v=")
                                ?.substringBefore('&')
                        }
                        path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore('/')
                        path.startsWith("/embed/") -> path.removePrefix("/embed/").substringBefore('/')
                        path.startsWith("/live/") -> path.removePrefix("/live/").substringBefore('/')
                        else -> null
                    }
                }
                else -> null
            }
            candidate?.takeIf { youtubeIdRegex.matches(it) }
        }.getOrNull()
    }

    fun instantThumbnailUrl(rawUrl: String): String? {
        val id = extractYouTubeVideoId(rawUrl) ?: return null
        return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    }

    fun isYouTubeUrl(rawUrl: String): Boolean = extractYouTubeVideoId(rawUrl) != null

    /**
     * Converts raw yt-dlp progress callbacks and stdout lines into clean plain-English status text.
     */
    fun formatProgressStatus(
        progressPercent: Float,
        etaInSeconds: Long,
        rawLine: String,
    ): String {
        val pct = progressPercent.toInt().coerceIn(0, 100)
        if (pct in 1..99) {
            return if (etaInSeconds > 0L) {
                "Downloading · $pct% · ${formatEta(etaInSeconds)} left"
            } else {
                "Downloading · $pct%"
            }
        }
        if (pct >= 100) {
            return if (rawLine.contains("embed", ignoreCase = true)) {
                "Embedding cover…"
            } else if (rawLine.contains("merg", ignoreCase = true)) {
                "Merging…"
            } else {
                "Saving…"
            }
        }

        val lower = rawLine.lowercase()
        return when {
            "embedthumbnail" in lower || "embedding thumbnail" in lower -> "Embedding cover…"
            "extractaudio" in lower || "converting" in lower || "ffmpeg" in lower -> "Converting…"
            "merger" in lower || "merging" in lower -> "Merging…"
            "metadata" in lower || "addmetadata" in lower -> "Saving details…"
            "subtitle" in lower || "writesub" in lower -> "Downloading subtitles…"
            "sponsorblock" in lower -> "Removing sponsor segments…"
            "download" in lower && "%" in lower -> "Downloading…"
            "hls" in lower || "fragment" in lower -> "Downloading…"
            "extracting url" in lower || "downloading webpage" in lower || "downloading player" in lower -> "Preparing…"
            else -> "Preparing…"
        }
    }

    private fun formatEta(seconds: Long): String {
        return if (seconds >= 60L) {
            val m = seconds / 60L
            val s = seconds % 60L
            "${m}m ${s}s"
        } else {
            "${seconds}s"
        }
    }
}
