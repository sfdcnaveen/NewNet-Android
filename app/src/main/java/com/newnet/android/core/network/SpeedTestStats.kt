package com.newnet.android.core.network

import kotlin.math.abs

/**
 * Pure statistical helpers for repeatable, outlier-resistant internet speed test measurements.
 */
object SpeedTestStats {

    /** Returns the median of positive samples (0 if empty). */
    fun medianLong(samples: List<Long>): Long {
        val sorted = samples.filter { it > 0L }.sorted()
        if (sorted.isEmpty()) return 0L
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2L
        }
    }

    /** Mean absolute difference between consecutive ping samples (RFC-style jitter estimate). */
    fun jitterMs(samples: List<Long>): Long {
        val valid = samples.filter { it > 0L }
        if (valid.size < 2) return 0L
        var sum = 0L
        for (i in 1 until valid.size) {
            sum += abs(valid[i] - valid[i - 1])
        }
        return sum / (valid.size - 1)
    }

    /**
     * Computes a trimmed mean (dropping [trimFraction] from both ends) so transient
     * TCP ramp-up or brief stalls do not produce erratic speed numbers.
     */
    fun trimmedMean(samples: List<Double>, trimFraction: Double = 0.15): Double {
        val valid = samples.filter { it.isFinite() && it >= 0.0 }.sorted()
        if (valid.isEmpty()) return 0.0
        if (valid.size < 4) return valid.average()
        val drop = (valid.size * trimFraction).toInt().coerceIn(0, (valid.size - 1) / 2)
        val slice = valid.subList(drop, valid.size - drop)
        return slice.average()
    }
}
