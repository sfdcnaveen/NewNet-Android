package com.newnet.android.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedFormatterTest {

    @Test
    fun formatsBytesPerSec() {
        assertEquals("512 B/s", SpeedFormatter.formatBytesPerSec(512.0))
        assertEquals("2.0 KB/s", SpeedFormatter.formatBytesPerSec(2048.0))
        assertEquals("1.50 MB/s", SpeedFormatter.formatBytesPerSec(1.5 * 1024.0 * 1024.0))
    }

    @Test
    fun computesMbps() {
        assertEquals(80.0, SpeedFormatter.bytesToMbps(10_000_000L, 1_000L), 0.01)
        assertEquals("80.0", SpeedFormatter.formatMbps(80.0))
        assertEquals("125", SpeedFormatter.formatMbps(125.4))
    }

    @Test
    fun formatsLatencyAndRelativeTime() {
        assertEquals("--", SpeedFormatter.formatLatencyMs(0L))
        assertEquals("24 ms", SpeedFormatter.formatLatencyMs(24L))
        assertEquals("Just now", SpeedFormatter.formatRelativeTime(100_000L, 120_000L))
        assertEquals("5m", SpeedFormatter.formatRelativeTime(0L, 300_000L))
        assertEquals("2h", SpeedFormatter.formatRelativeTime(0L, 7_200_000L))
    }
}
