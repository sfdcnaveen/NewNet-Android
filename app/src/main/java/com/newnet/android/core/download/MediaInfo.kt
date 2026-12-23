package com.newnet.android.core.download

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class MediaInfoFormat(
    @SerialName("format_id") val formatId: String = "",
    @SerialName("format_note") val formatNote: String? = null,
    val ext: String? = null,
    val vcodec: String? = null,
    val acodec: String? = null,
    val width: Double? = null,
    val height: Double? = null,
    val fps: Double? = null,
    val abr: Double? = null,
    val filesize: Double? = null,
    @SerialName("filesize_approx") val filesizeApprox: Double? = null,
) {
    val isVideoOnly: Boolean get() = acodec.isNullOrEmpty() || acodec == "none"
    val isAudioOnly: Boolean get() = vcodec.isNullOrEmpty() || vcodec == "none"
    val sizeBytes: Long get() = (filesize ?: filesizeApprox ?: 0.0).toLong()
}

@Serializable
data class MediaInfoSummary(
    val id: String = "",
    val title: String = "",
    val uploader: String? = null,
    val channel: String? = null,
    val thumbnail: String? = null,
    val duration: Double? = null,
    val extractor: String? = null,
    @SerialName("extractor_key") val extractorKey: String = "",
    @SerialName("_type") val type: String? = null,
    val formats: List<MediaInfoFormat> = emptyList(),
    @SerialName("playlist_count") val playlistCount: Int? = null,
    val entries: List<PlaylistEntrySummary> = emptyList(),
) {
    val isPlaylist: Boolean get() = type == "playlist" || entries.isNotEmpty()
    val displayAuthor: String get() = uploader ?: channel ?: extractorKey
    val itemCount: Int get() = playlistCount ?: entries.size
}

@Serializable
data class PlaylistEntrySummary(
    val id: String = "",
    val title: String = "",
    val duration: Double? = null,
)

/**
 * Pure parser for yt-dlp `--dump-single-json` output (supports both single videos and playlists).
 */
object MediaInfoParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(rawJson: String): MediaInfoSummary? {
        if (rawJson.isBlank()) return null
        return runCatching {
            json.decodeFromString<MediaInfoSummary>(rawJson.trim())
        }.getOrNull()
    }

    /** Returns concise human-readable video format options deduplicated by height+ext. */
    fun pickVideoFormats(summary: MediaInfoSummary): List<MediaInfoFormat> {
        return summary.formats
            .filter { !it.isAudioOnly && (it.height ?: 0.0) >= 144.0 && it.formatId.isNotBlank() }
            .sortedWith(compareByDescending<MediaInfoFormat> { it.height ?: 0.0 }.thenByDescending { it.sizeBytes })
            .distinctBy { "${it.height?.toInt()}_${it.ext}" }
            .take(8)
    }

    /** Returns concise audio-only format options sorted by bitrate descending. */
    fun pickAudioFormats(summary: MediaInfoSummary): List<MediaInfoFormat> {
        return summary.formats
            .filter { it.isAudioOnly && !it.isVideoOnly && it.formatId.isNotBlank() }
            .sortedByDescending { it.abr ?: 0.0 }
            .distinctBy { "${it.ext}_${it.abr?.toInt()}" }
            .take(5)
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) "%.2f GB".format(mb / 1024.0) else "%.1f MB".format(mb)
    }
}
