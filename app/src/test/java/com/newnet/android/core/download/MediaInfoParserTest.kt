package com.newnet.android.core.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaInfoParserTest {

    @Test
    fun parsesSingleVideoAndPicksDeduplicatedFormats() {
        val raw = """
            {
              "id": "abc",
              "title": "Sample Video",
              "uploader": "Creator",
              "duration": 185.0,
              "thumbnail": "https://i.ytimg.com/vi/abc/hqdefault.jpg",
              "formats": [
                {"format_id": "137", "ext": "mp4", "vcodec": "avc1", "acodec": "none", "height": 1080, "filesize": 52428800},
                {"format_id": "22", "ext": "mp4", "vcodec": "avc1", "acodec": "mp4a", "height": 720, "filesize": 20971520},
                {"format_id": "251", "ext": "webm", "vcodec": "none", "acodec": "opus", "abr": 160.0}
              ]
            }
        """.trimIndent()

        val summary = MediaInfoParser.parse(raw)
        assertNotNull(summary)
        assertFalse(summary!!.isPlaylist)
        assertEquals("Sample Video", summary.title)
        assertEquals("Creator", summary.displayAuthor)

        val videoFormats = MediaInfoParser.pickVideoFormats(summary)
        assertEquals(2, videoFormats.size)
        assertEquals("137", videoFormats[0].formatId)

        val audioFormats = MediaInfoParser.pickAudioFormats(summary)
        assertEquals(1, audioFormats.size)
        assertEquals("251", audioFormats[0].formatId)
    }

    @Test
    fun parsesPlaylistSummary() {
        val raw = """
            {
              "_type": "playlist",
              "title": "Favorites",
              "playlist_count": 2,
              "entries": [
                {"id": "1", "title": "One"},
                {"id": "2", "title": "Two"}
              ]
            }
        """.trimIndent()
        val summary = MediaInfoParser.parse(raw)
        assertNotNull(summary)
        assertTrue(summary!!.isPlaylist)
        assertEquals(2, summary.itemCount)
    }
}
