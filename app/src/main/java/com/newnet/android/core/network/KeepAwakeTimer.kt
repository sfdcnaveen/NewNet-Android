package com.newnet.android.core.network

/**
 * Pure Kotlin timer math & formatting matching macOS NewNet KeepAwakeService.
 */
object KeepAwakeTimer {
    /** Duration presets matching macOS NewNet: 0 = Indefinite, 15m, 30m, 1h, 2h. */
    val PRESET_MINUTES: List<Int> = listOf(0, 15, 30, 60, 120)

    fun presetLabel(minutes: Int, isTimedActive: Boolean): String {
        val base = when (minutes) {
            0 -> "∞"
            15 -> "15m"
            30 -> "30m"
            60 -> "1h"
            120 -> "2h"
            else -> "${minutes}m"
        }
        return if (isTimedActive && minutes > 0) "+$base" else base
    }

    fun computeEndEpochMs(minutes: Int, nowEpochMs: Long): Long {
        if (minutes <= 0) return 0L
        return nowEpochMs + minutes * 60_000L
    }

    fun addMinutes(currentEndEpochMs: Long, minutes: Int, nowEpochMs: Long): Long {
        if (minutes <= 0) return 0L
        val base = if (currentEndEpochMs > nowEpochMs) currentEndEpochMs else nowEpochMs
        return base + minutes * 60_000L
    }

    fun computeRemainingSeconds(endEpochMs: Long, nowEpochMs: Long): Int? {
        if (endEpochMs <= 0L) return null
        val diffMs = endEpochMs - nowEpochMs
        if (diffMs <= 0L) return 0
        return ((diffMs + 999L) / 1000L).toInt()
    }

    fun formatRemaining(remainingSeconds: Int?): String {
        if (remainingSeconds == null) return "Indefinite"
        val safe = remainingSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, mins, secs)
        } else {
            "%02d:%02d".format(mins, secs)
        }
    }
}
