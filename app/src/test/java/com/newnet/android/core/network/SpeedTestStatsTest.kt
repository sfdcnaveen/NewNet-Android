package com.newnet.android.core.network

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedTestStatsTest {

    @Test
    fun medianLong_returnsMiddleOrAverageIgnoringNonPositive() {
        assertEquals(0L, SpeedTestStats.medianLong(emptyList()))
        assertEquals(42L, SpeedTestStats.medianLong(listOf(0L, 12L, 42L, 120L)))
        assertEquals(45L, SpeedTestStats.medianLong(listOf(10L, 40L, 50L, 90L)))
    }

    @Test
    fun jitterMs_computesMeanAbsoluteDiff() {
        assertEquals(0L, SpeedTestStats.jitterMs(listOf(20L)))
        // |24-20| + |22-24| + |30-22| = 4 + 2 + 8 = 14 / 3 = 4
        assertEquals(4L, SpeedTestStats.jitterMs(listOf(20L, 24L, 22L, 30L)))
    }

    @Test
    fun trimmedMean_dropsOutliers() {
        val samples = listOf(1.0, 99.0, 100.0, 101.0, 100.0, 102.0, 98.0, 500.0)
        val trimmed = SpeedTestStats.trimmedMean(samples, trimFraction = 0.15)
        assertEquals(100.0, trimmed, 1.5)
    }

    @Test
    fun overlapBytes_proratesAcrossWarmupAndDeadline() {
        // Entirely before steady window
        assertEquals(0L, SpeedTestStats.overlapBytes(1000L, 0L, 100L, 150L, 800L))
        // Entirely inside steady window
        assertEquals(1000L, SpeedTestStats.overlapBytes(1000L, 200L, 400L, 150L, 800L))
        // Half in warmup (50..100), half in steady (100..150)
        assertEquals(500L, SpeedTestStats.overlapBytes(1000L, 50L, 150L, 100L, 800L))
        // Straddling deadline (700..900 with deadline 800)
        assertEquals(500L, SpeedTestStats.overlapBytes(1000L, 700L, 900L, 100L, 800L))
        // Zero duration request
        assertEquals(0L, SpeedTestStats.overlapBytes(1000L, 200L, 200L, 100L, 800L))
    }

    @Test
    fun chooseUploadChunkBytes_scalesWithThroughput() {
        assertEquals(SpeedTestStats.UPLOAD_CHUNK_SMALL, SpeedTestStats.chooseUploadChunkBytes(5.0))
        assertEquals(SpeedTestStats.UPLOAD_CHUNK_MEDIUM, SpeedTestStats.chooseUploadChunkBytes(45.0))
        assertEquals(SpeedTestStats.UPLOAD_CHUNK_LARGE, SpeedTestStats.chooseUploadChunkBytes(150.0))
        assertEquals(SpeedTestStats.UPLOAD_CHUNK_XLARGE, SpeedTestStats.chooseUploadChunkBytes(500.0))
    }
}
