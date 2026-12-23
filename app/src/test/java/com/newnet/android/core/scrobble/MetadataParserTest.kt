package com.newnet.android.core.scrobble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MetadataParserTest {

    @Test
    fun parse_stripsJunkAndTopicSuffix() {
        val track = MetadataParser.parse(
            rawTitle = "Nude (Official Music Video) [HD]",
            rawArtist = "Radiohead - Topic",
            rawAlbum = "In Rainbows (Explicit)",
            durationMs = 255_000L,
            sourcePackage = "com.google.android.apps.youtube.music",
        )
        assertNotNull(track)
        assertEquals("Nude", track!!.title)
        assertEquals("Radiohead", track.artist)
        assertEquals("In Rainbows", track.album)
    }

    @Test
    fun parse_splitsCombinedArtistTitleWhenArtistMissing() {
        val track = MetadataParser.parse(
            rawTitle = "Daft Punk - Harder Better Faster Stronger (Official Audio)",
            rawArtist = "YouTube",
            rawAlbum = "",
            durationMs = 224_000L,
            sourcePackage = "com.google.android.youtube",
        )
        assertNotNull(track)
        assertEquals("Daft Punk", track!!.artist)
        assertEquals("Harder Better Faster Stronger", track.title)
    }

    @Test
    fun parse_filtersAdvertisementsAndPlaceholders() {
        assertNull(MetadataParser.parse("Advertisement", "Spotify", "", 15_000L, "com.spotify.music"))
        assertNull(MetadataParser.parse("   ", "Artist", "", 200_000L, "com.spotify.music"))
        assertNull(MetadataParser.parse("Unknown Title", "Unknown Artist", "", 200_000L, "pkg"))
    }
}
