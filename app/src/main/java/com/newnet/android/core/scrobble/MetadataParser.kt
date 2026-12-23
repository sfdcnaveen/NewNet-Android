package com.newnet.android.core.scrobble

/**
 * Normalizes noisy media notification metadata into clean track/artist/album fields
 * and filters out ads, placeholders, and non-music entries.
 */
object MetadataParser {

    private val junkPatterns = listOf(
        Regex("""\s*[\(\[]\s*(official\s*(music\s*)?video|official\s*audio|lyric\s*video|lyrics|visualizer|hd|4k|hq|mv|m/v)\s*[\)\]]""", RegexOption.IGNORE_CASE),
        Regex("""\s*[\(\[]\s*(explicit|clean)\s*[\)\]]""", RegexOption.IGNORE_CASE),
        Regex("""\s+-\s+Topic$""", RegexOption.IGNORE_CASE),
    )

    private val dashSeparators = listOf(" — ", " – ", " - ")

    private val blockedTitles = setOf(
        "advertisement",
        "spotify",
        "youtube music",
        "unknown",
        "unknown title",
        "loading...",
        "buffering...",
    )

    private val blockedArtists = setOf(
        "unknown",
        "unknown artist",
        "advertisement",
    )

    fun parse(
        rawTitle: String?,
        rawArtist: String?,
        rawAlbum: String?,
        durationMs: Long,
        sourcePackage: String,
    ): TrackInfo? {
        var title = cleanWhitespace(rawTitle.orEmpty())
        var artist = cleanWhitespace(rawArtist.orEmpty())
        var album = cleanWhitespace(rawAlbum.orEmpty())

        if (title.isBlank()) return null

        // Some players (especially YouTube / browsers) put "Artist - Title" into title.
        if (artist.isBlank() || artist.equals("YouTube", ignoreCase = true) || artist.equals("YouTube Music", ignoreCase = true)) {
            val split = splitArtistTitle(title)
            if (split != null) {
                artist = split.first
                title = split.second
            }
        }

        title = stripJunk(title)
        artist = stripJunk(artist)
        album = stripJunk(album)

        // Strip trailing " - Topic" from YouTube Music auto-generated channels
        artist = artist.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "").trim()

        if (title.isBlank() || artist.isBlank()) return null
        if (title.lowercase() in blockedTitles) return null
        if (artist.lowercase() in blockedArtists) return null

        return TrackInfo(
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs.coerceAtLeast(0L),
            sourcePackage = sourcePackage,
        )
    }

    fun stripJunk(input: String): String {
        var result = cleanWhitespace(input)
        for (pattern in junkPatterns) {
            result = result.replace(pattern, "")
        }
        return cleanWhitespace(result).trim('-', ' ', '–', '—')
    }

    fun splitArtistTitle(combined: String): Pair<String, String>? {
        for (sep in dashSeparators) {
            val idx = combined.indexOf(sep)
            if (idx > 0 && idx + sep.length < combined.length) {
                val left = cleanWhitespace(combined.substring(0, idx))
                val right = cleanWhitespace(combined.substring(idx + sep.length))
                if (left.isNotBlank() && right.isNotBlank()) {
                    return left to right
                }
            }
        }
        return null
    }

    private fun cleanWhitespace(value: String): String {
        return value.replace(Regex("""\s+"""), " ").trim()
    }
}
