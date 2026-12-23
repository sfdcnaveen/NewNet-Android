package com.newnet.android.core.download

/**
 * Represents an optional start/end media trim range in whole seconds.
 */
data class TrimRange(
    val startSeconds: Int = 0,
    val endSeconds: Int? = null,
) {
    val isActive: Boolean
        get() = startSeconds > 0 || endSeconds != null

    fun isValid(): Boolean {
        if (startSeconds < 0) return false
        val end = endSeconds ?: return true
        return end > startSeconds
    }

    fun toSectionArg(): String? {
        if (!isActive || !isValid()) return null
        val start = formatTimestamp(startSeconds)
        val end = endSeconds?.let { formatTimestamp(it) } ?: "inf"
        return "*$start-$end"
    }

    fun displayLabel(): String {
        if (!isActive) return "Full"
        val start = formatTimestamp(startSeconds)
        val end = endSeconds?.let { formatTimestamp(it) } ?: "end"
        return "$start–$end"
    }

    companion object {
        val FULL = TrimRange()
        val FIRST_30S = TrimRange(startSeconds = 0, endSeconds = 30)
        val FIRST_60S = TrimRange(startSeconds = 0, endSeconds = 60)

        fun formatTimestamp(totalSeconds: Int): String {
            val safe = totalSeconds.coerceAtLeast(0)
            val hours = safe / 3600
            val minutes = (safe % 3600) / 60
            val seconds = safe % 60
            return if (hours > 0) {
                "%d:%02d:%02d".format(hours, minutes, seconds)
            } else {
                "%02d:%02d".format(minutes, seconds)
            }
        }

        fun parseTimestamp(raw: String): Int? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val parts = trimmed.split(":")
            return try {
                when (parts.size) {
                    1 -> parts[0].toInt().takeIf { it >= 0 }
                    2 -> {
                        val m = parts[0].toInt()
                        val s = parts[1].toInt()
                        if (m >= 0 && s in 0..59) m * 60 + s else null
                    }
                    3 -> {
                        val h = parts[0].toInt()
                        val m = parts[1].toInt()
                        val s = parts[2].toInt()
                        if (h >= 0 && m in 0..59 && s in 0..59) h * 3600 + m * 60 + s else null
                    }
                    else -> null
                }
            } catch (_: NumberFormatException) {
                null
            }
        }
    }
}
