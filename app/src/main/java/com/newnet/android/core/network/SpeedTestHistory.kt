package com.newnet.android.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SpeedTestHistoryEntry(
    val timestampEpochMs: Long,
    val pingMs: Long,
    val jitterMs: Long = 0L,
    val loadedDownloadPingMs: Long = 0L,
    val loadedUploadPingMs: Long = 0L,
    val downloadMbps: Double,
    val uploadMbps: Double,
)

/**
 * Pure Kotlin helper persisting a compact bounded list of recent speed test results
 * as JSON inside DataStore (no Room database required).
 */
object SpeedTestHistory {
    const val MAX_ENTRIES = 20
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(rawJson: String): List<SpeedTestHistoryEntry> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<SpeedTestHistoryEntry>>(rawJson)
                .sortedByDescending { it.timestampEpochMs }
                .take(MAX_ENTRIES)
        }.getOrDefault(emptyList())
    }

    fun append(
        existing: List<SpeedTestHistoryEntry>,
        entry: SpeedTestHistoryEntry,
        maxEntries: Int = MAX_ENTRIES,
    ): List<SpeedTestHistoryEntry> {
        return (listOf(entry) + existing)
            .sortedByDescending { it.timestampEpochMs }
            .take(maxEntries.coerceAtLeast(1))
    }

    fun encode(entries: List<SpeedTestHistoryEntry>): String {
        return json.encodeToString(entries.take(MAX_ENTRIES))
    }
}
