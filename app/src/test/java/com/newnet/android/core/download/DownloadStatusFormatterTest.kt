package com.newnet.android.core.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadStatusFormatterTest {

    @Test
    fun extractsYouTubeIdsAndInstantThumbnails() {
        assertEquals("wK81_HfQgDI", DownloadStatusFormatter.extractYouTubeVideoId("https://www.youtube.com/watch?v=wK81_HfQgDI&t=30"))
        assertEquals("wK81_HfQgDI", DownloadStatusFormatter.extractYouTubeVideoId("https://youtu.be/wK81_HfQgDI?si=abc"))
        assertEquals("abcDEF12345", DownloadStatusFormatter.extractYouTubeVideoId("https://youtube.com/shorts/abcDEF12345"))
        assertEquals("abcDEF12345", DownloadStatusFormatter.extractYouTubeVideoId("https://music.youtube.com/watch?v=abcDEF12345"))
        assertEquals(
            "https://i.ytimg.com/vi/wK81_HfQgDI/hqdefault.jpg",
            DownloadStatusFormatter.instantThumbnailUrl("https://youtu.be/wK81_HfQgDI"),
        )
        assertNull(DownloadStatusFormatter.extractYouTubeVideoId("https://instagram.com/reel/abc"))
    }

    @Test
    fun formatsRawYtDlpLinesIntoPlainEnglish() {
        assertEquals("Preparing…", DownloadStatusFormatter.formatProgressStatus(0f, -1L, "[youtube] wK81_HfQgDI: Downloading playback"))
        assertEquals("Downloading · 42% · 8s left", DownloadStatusFormatter.formatProgressStatus(42f, 8L, "[download] 42%"))
        assertEquals("Downloading · 75%", DownloadStatusFormatter.formatProgressStatus(75f, 0L, "[download] 75%"))
        assertEquals("Merging…", DownloadStatusFormatter.formatProgressStatus(0f, -1L, "[Merger] Merging formats into mp4"))
        assertEquals("Embedding cover…", DownloadStatusFormatter.formatProgressStatus(0f, -1L, "[EmbedThumbnail] Adding thumbnail"))
        assertEquals("Converting…", DownloadStatusFormatter.formatProgressStatus(0f, -1L, "[ExtractAudio] Destination: out.mp3"))
    }
}
