package com.newnet.android.core.torrent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TorrentUtilsTest {

    @Test
    fun parsesHexAndBase32MagnetLinks() {
        val hexMagnet = "magnet:?xt=urn:btih:0123456789ABCDEF0123456789ABCDEF01234567&dn=Ubuntu+ISO&tr=udp://tracker.example:1337"
        assertTrue(TorrentUtils.isMagnetUri(hexMagnet))
        assertEquals("0123456789abcdef0123456789abcdef01234567", TorrentUtils.extractMagnetHash(hexMagnet))
        assertEquals("Ubuntu ISO", TorrentUtils.extractMagnetDisplayName(hexMagnet))

        val base32Magnet = "magnet:?xt=urn:btih:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
        assertTrue(TorrentUtils.isMagnetUri(base32Magnet))
        assertEquals("0000000000000000000000000000000000000000", TorrentUtils.extractMagnetHash(base32Magnet))

        assertEquals(hexMagnet, TorrentUtils.extractFirstMagnetUri("check this link: $hexMagnet."))
        assertFalse(TorrentUtils.isMagnetUri("https://example.com/file.mp4"))
        assertNull(TorrentUtils.extractMagnetHash("https://example.com"))
    }

    @Test
    fun formatsBytesSpeedAndEtaCleanly() {
        assertEquals("0 B", TorrentUtils.formatBytes(0))
        assertEquals("512 KB", TorrentUtils.formatBytes(512L * 1024L))
        assertEquals("12.5 MB", TorrentUtils.formatBytes((12.5 * 1024 * 1024).toLong()))
        assertEquals("2.00 GB", TorrentUtils.formatBytes(2L * 1024L * 1024L * 1024L))
        assertEquals("1.0 MB/s", TorrentUtils.formatSpeed(1024L * 1024L))
        assertEquals("∞", TorrentUtils.formatEta(1000L, 0L))
        assertEquals("45s", TorrentUtils.formatEta(45_000L, 1_000L))
        assertEquals("2m 5s", TorrentUtils.formatEta(125_000L, 1_000L))
    }
}
