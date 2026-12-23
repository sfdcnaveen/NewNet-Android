package com.newnet.android.core.download

/**
 * Pure Seal-inspired download options model covering format sorting, quality, subtitles,
 * SponsorBlock, metadata/thumbnail/chapter embedding, playlist handling, performance, and archive.
 */
enum class DownloadFormat(val label: String, val extension: String) {
    VIDEO("Video", "mp4"),
    AUDIO_MP3("MP3", "mp3"),
    AUDIO_M4A("M4A", "m4a"),
    AUDIO_OPUS("Opus", "opus"),
    GIF("GIF", "gif"),
    RINGTONE("Ringtone", "m4a"),
}

enum class VideoResolution(val label: String, val maxHeight: Int) {
    BEST("Best", 0),
    UHD_2160("2160p", 2160),
    QHD_1440("1440p", 1440),
    FHD_1080("1080p", 1080),
    HD_720("720p", 720),
    SD_480("480p", 480),
    SD_360("360p", 360),
}

enum class VideoCodecPreset(val label: String) {
    COMPATIBILITY("H.264"),
    QUALITY("VP9/AV1"),
}

enum class AudioQualityPreset(val label: String, val ytdlpQuality: String, val abrSort: String) {
    HIGH("High", "0", "abr~192"),
    MEDIUM("Medium", "5", "abr~128"),
    LOW("Low", "9", "abr~64"),
}

enum class SubtitleFormat(val label: String, val arg: String) {
    EMBED("Original", ""),
    SRT("SRT", "srt"),
    VTT("VTT", "vtt"),
    ASS("ASS", "ass"),
    LRC("LRC", "lrc"),
}

data class SealDownloadOptions(
    val resolution: VideoResolution = VideoResolution.FHD_1080,
    val videoCodecPreset: VideoCodecPreset = VideoCodecPreset.COMPATIBILITY,
    val mergeToMkv: Boolean = false,
    val audioQuality: AudioQualityPreset = AudioQualityPreset.HIGH,
    val formatIdOverride: String = "",

    // Media & metadata embedding
    val embedMetadata: Boolean = true,
    val embedThumbnail: Boolean = true,
    val embedChapters: Boolean = true,
    val splitByChapters: Boolean = false,
    val saveThumbnailFile: Boolean = false,

    // Subtitles
    val downloadSubtitles: Boolean = false,
    val embedSubtitles: Boolean = true,
    val includeAutoSubtitles: Boolean = false,
    val subtitleLanguage: String = "en",
    val subtitleFormat: SubtitleFormat = SubtitleFormat.SRT,

    // SponsorBlock
    val sponsorBlockEnabled: Boolean = false,
    val sponsorBlockCategories: String = DEFAULT_SPONSORBLOCK_CATEGORIES,

    // Playlist & output control
    val downloadPlaylist: Boolean = false,
    val restrictFilenames: Boolean = false,
    val useDownloadArchive: Boolean = false,

    // Network & performance
    val concurrentFragments: Int = 4,
    val forceIpv4: Boolean = false,
    val rateLimitKbps: Int? = null,

    // Optional custom command template arguments (whitespace-tokenized safely, no shell)
    val customArgs: String = "",
) {
    companion object {
        const val DEFAULT_SPONSORBLOCK_CATEGORIES =
            "sponsor,intro,outro,selfpromo,interaction,preview,music_offtopic"

        val SPONSORBLOCK_ALL_CATEGORIES = listOf(
            "sponsor" to "Sponsor",
            "intro" to "Intro",
            "outro" to "Outro",
            "selfpromo" to "Self-promo",
            "interaction" to "Reminders",
            "preview" to "Preview",
            "music_offtopic" to "Non-music",
            "filler" to "Filler",
        )
    }
}

data class DownloadSpec(
    val url: String,
    val format: DownloadFormat,
    val outputDir: String,
    val trimRange: TrimRange = TrimRange.FULL,
    val maxVideoHeight: Int = 1080,
    val options: SealDownloadOptions = SealDownloadOptions(
        resolution = when (maxVideoHeight) {
            2160 -> VideoResolution.UHD_2160
            1440 -> VideoResolution.QHD_1440
            720 -> VideoResolution.HD_720
            480 -> VideoResolution.SD_480
            360 -> VideoResolution.SD_360
            0 -> VideoResolution.BEST
            else -> VideoResolution.FHD_1080
        },
    ),
    val archiveFilePath: String? = null,
)

/**
 * Pure builder for yt-dlp command-line arguments mirroring JunkFood02/Seal features:
 * format sorting, resolution/codec presets, custom format IDs, metadata/thumbnail/chapter
 * embedding, chapter splitting, subtitles, SponsorBlock, playlists, concurrent fragments,
 * rate limiting, force IPv4, download archive, and safe custom templates.
 */
object DownloadCommandBuilder {

    private val blockedCustomFlags = setOf(
        "--exec",
        "--exec-before-download",
        "--batch-file",
        "-a",
        "--config-location",
        "--config",
        "--paths",
        "-P",
        "--output",
        "-o",
        "--no-check-certificates",
        "--no-check-certificate",
    )

    fun buildArgs(spec: DownloadSpec): Map<String, List<String>> {
        require(UrlValidator.isValidHttpsUrl(spec.url)) { "Only valid HTTPS URLs are allowed" }
        require(spec.trimRange.isValid()) { "Invalid trim range" }

        val opts = spec.options
        val options = linkedMapOf<String, MutableList<String>>()
        fun addFlag(flag: String) {
            options.getOrPut(flag) { mutableListOf() }
        }
        fun addOption(flag: String, value: String) {
            options.getOrPut(flag) { mutableListOf() }.add(value)
        }

        addFlag("--no-mtime")
        if (opts.restrictFilenames) addFlag("--restrict-filenames")
        if (opts.forceIpv4) addFlag("-4")
        if (opts.concurrentFragments > 1) {
            addOption("--concurrent-fragments", opts.concurrentFragments.coerceIn(1, 16).toString())
        }
        opts.rateLimitKbps?.takeIf { it in 1..1_000_000 }?.let { rate ->
            addOption("-r", "${rate}K")
        }
        if (opts.useDownloadArchive && !spec.archiveFilePath.isNullOrBlank()) {
            addOption("--download-archive", spec.archiveFilePath)
        }

        if (opts.downloadPlaylist) {
            addFlag("--yes-playlist")
            addOption("-o", "${spec.outputDir}/%(playlist_index)02d - %(title).120s.%(ext)s")
        } else {
            addFlag("--no-playlist")
            val outputName = if (opts.splitByChapters) {
                "chapter:${spec.outputDir}/%(section_number)02d - %(section_title).120s.%(ext)s"
            } else {
                "${spec.outputDir}/%(title).120s.%(ext)s"
            }
            addOption("-o", outputName)
        }

        val sectionArg = spec.trimRange.toSectionArg()
        if (sectionArg != null) {
            addOption("--download-sections", sectionArg)
            addFlag("--force-keyframes-at-cuts")
        }

        when (spec.format) {
            DownloadFormat.VIDEO -> {
                if (opts.formatIdOverride.isNotBlank()) {
                    addOption("-f", opts.formatIdOverride.trim())
                } else {
                    val sorter = buildVideoFormatSorter(opts.resolution, opts.videoCodecPreset)
                    if (sorter.isNotEmpty()) addOption("-S", sorter)
                }
                if (opts.mergeToMkv) {
                    addOption("--remux-video", "mkv")
                    addOption("--merge-output-format", "mkv")
                } else {
                    addOption("--merge-output-format", "mp4")
                }
                if (opts.embedMetadata) {
                    addFlag("--embed-metadata")
                    addFlag("--no-embed-info-json")
                }
                if (opts.embedThumbnail) {
                    addFlag("--embed-thumbnail")
                    addOption("--convert-thumbnails", "jpg")
                }
                if (opts.embedChapters && sectionArg == null) {
                    addFlag("--embed-chapters")
                }
                if (opts.splitByChapters) {
                    addFlag("--split-chapters")
                }
                applySubtitles(opts, ::addFlag, ::addOption)
            }

            DownloadFormat.AUDIO_MP3,
            DownloadFormat.AUDIO_M4A,
            DownloadFormat.AUDIO_OPUS,
            -> {
                addFlag("-x")
                if (opts.formatIdOverride.isNotBlank()) {
                    addOption("-f", opts.formatIdOverride.trim())
                } else {
                    addOption("-f", "bestaudio/best")
                    val audioFmt = when (spec.format) {
                        DownloadFormat.AUDIO_MP3 -> "mp3"
                        DownloadFormat.AUDIO_M4A -> "m4a"
                        DownloadFormat.AUDIO_OPUS -> "opus"
                        DownloadFormat.VIDEO,
                        DownloadFormat.GIF,
                        DownloadFormat.RINGTONE,
                        -> error("Unreachable")
                    }
                    addOption("--audio-format", audioFmt)
                    addOption("--audio-quality", opts.audioQuality.ytdlpQuality)
                }
                if (opts.embedMetadata) {
                    addFlag("--embed-metadata")
                    addOption("--parse-metadata", "%(release_year,upload_date)s:%(meta_date)s")
                    if (opts.downloadPlaylist) {
                        addOption("--parse-metadata", "%(album,playlist,title)s:%(meta_album)s")
                        addOption("--parse-metadata", "%(track_number,playlist_index)d:%(meta_track)s")
                    } else {
                        addOption("--parse-metadata", "%(album,title)s:%(meta_album)s")
                    }
                }
                if (opts.embedThumbnail) {
                    addFlag("--embed-thumbnail")
                    addOption("--convert-thumbnails", "jpg")
                }
                if (opts.splitByChapters) {
                    addFlag("--split-chapters")
                }
                applySubtitles(opts, ::addFlag, ::addOption)
            }

            DownloadFormat.RINGTONE -> {
                addOption("-f", "bestaudio/best")
                addFlag("-x")
                addOption("--audio-format", "m4a")
                addOption("--audio-quality", "0")
                if (!spec.trimRange.isActive) {
                    addOption("--download-sections", "*00:00-00:30")
                    addFlag("--force-keyframes-at-cuts")
                }
            }

            DownloadFormat.GIF -> {
                addOption("-f", "bestvideo[height<=480]/best[height<=480]/best")
                addOption("--recode-video", "gif")
            }
        }

        if (opts.sponsorBlockEnabled && opts.sponsorBlockCategories.isNotBlank()) {
            addOption("--sponsorblock-remove", opts.sponsorBlockCategories.trim())
        }

        if (opts.saveThumbnailFile) {
            addFlag("--write-thumbnail")
            addOption("--convert-thumbnails", "png")
        }

        // Safely append custom yt-dlp template tokens (blocked unsafe/exec/path override flags).
        if (opts.customArgs.isNotBlank()) {
            val tokens = tokenizeArgs(opts.customArgs)
            var i = 0
            while (i < tokens.size) {
                val tok = tokens[i]
                if (tok.startsWith("-") && tok !in blockedCustomFlags) {
                    val next = tokens.getOrNull(i + 1)
                    if (next != null && !next.startsWith("-")) {
                        addOption(tok, next)
                        i += 2
                    } else {
                        addFlag(tok)
                        i += 1
                    }
                } else {
                    i += 1
                }
            }
        }

        return options
    }

    fun buildVideoFormatSorter(
        resolution: VideoResolution,
        codecPreset: VideoCodecPreset,
    ): String {
        val parts = mutableListOf<String>()
        if (codecPreset == VideoCodecPreset.COMPATIBILITY) {
            parts.add("proto,vcodec:h264,ext")
            if (resolution.maxHeight > 0) parts.add("res:${resolution.maxHeight}")
        } else {
            if (resolution.maxHeight > 0) parts.add("res:${resolution.maxHeight}")
            parts.add("vcodec:vp9.2")
        }
        return parts.joinToString(",")
    }

    private fun applySubtitles(
        opts: SealDownloadOptions,
        addFlag: (String) -> Unit,
        addOption: (String, String) -> Unit,
    ) {
        if (!opts.downloadSubtitles) return
        if (opts.includeAutoSubtitles) {
            addFlag("--write-auto-subs")
        }
        if (opts.subtitleLanguage.isNotBlank()) {
            addOption("--sub-langs", opts.subtitleLanguage.trim())
        }
        if (opts.embedSubtitles) {
            addFlag("--embed-subs")
        } else {
            addFlag("--write-subs")
        }
        if (opts.subtitleFormat.arg.isNotEmpty()) {
            addOption("--convert-subs", opts.subtitleFormat.arg)
        }
    }

    fun tokenizeArgs(raw: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes: Char? = null
        for (ch in raw) {
            when {
                inQuotes != null && ch == inQuotes -> inQuotes = null
                inQuotes == null && (ch == '"' || ch == '\'') -> inQuotes = ch
                inQuotes == null && ch.isWhitespace() -> {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }
}
