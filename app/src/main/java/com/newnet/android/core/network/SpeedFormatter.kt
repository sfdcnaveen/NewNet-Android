package com.newnet.android.core.network

/**
 * Formatting helpers for network throughput, ping latency, and relative timestamps.
 */
object SpeedFormatter {

    fun formatBytesPerSec(bytesPerSec: Double): String {
        val safe = bytesPerSec.coerceAtLeast(0.0)
        return when {
            safe < 1_024.0 -> "${safe.toInt()} B/s"
            safe < 1_024.0 * 1_024.0 -> "%.1f KB/s".format(safe / 1_024.0)
            else -> "%.2f MB/s".format(safe / (1_024.0 * 1_024.0))
        }
    }

    fun formatMbps(mbps: Double): String {
        val safe = mbps.coerceAtLeast(0.0)
        return when {
            safe < 10.0 -> "%.2f".format(safe)
            safe < 100.0 -> "%.1f".format(safe)
            else -> "%.0f".format(safe)
        }
    }

    fun bytesToMbps(bytes: Long, durationMs: Long): Double {
        if (bytes <= 0L || durationMs <= 0L) return 0.0
        val bits = bytes.toDouble() * 8.0
        val seconds = durationMs.toDouble() / 1_000.0
        return (bits / seconds) / 1_000_000.0
    }

    fun formatLatencyMs(latencyMs: Long): String {
        return if (latencyMs <= 0L) "--" else "$latencyMs ms"
    }

    fun formatRelativeTime(timestampEpochMs: Long, nowEpochMs: Long): String {
        val diffSec = ((nowEpochMs - timestampEpochMs) / 1_000L).coerceAtLeast(0L)
        return when {
            diffSec < 60L -> "Just now"
            diffSec < 3_600L -> "${diffSec / 60L}m"
            diffSec < 86_400L -> "${diffSec / 3_600L}h"
            diffSec < 604_800L -> "${diffSec / 86_400L}d"
            else -> "${diffSec / 604_800L}w"
        }
    }
}
