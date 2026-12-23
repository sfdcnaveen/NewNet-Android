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
}
