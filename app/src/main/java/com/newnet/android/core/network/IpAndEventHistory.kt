package com.newnet.android.core.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PublicIpHistoryEntry(
    val ip: String,
    val edgePop: String? = null,
    val countryCode: String? = null,
    val transport: String = "",
    val timestampEpochMs: Long,
)

/**
 * Pure Kotlin helper for bounded public IP change history stored in DataStore.
 * Skips consecutive identical IP+PoP+transport records unless the IP actually changed.
 */
object PublicIpHistory {
    const val MAX_ENTRIES = 20
    private val json = Json { ignoreUnknownKeys = true }

    fun decode(rawJson: String): List<PublicIpHistoryEntry> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<PublicIpHistoryEntry>>(rawJson)
                .sortedByDescending { it.timestampEpochMs }
                .take(MAX_ENTRIES)
        }.getOrDefault(emptyList())
    }

    fun record(
        existing: List<PublicIpHistoryEntry>,
        entry: PublicIpHistoryEntry,
        maxEntries: Int = MAX_ENTRIES,
    ): List<PublicIpHistoryEntry> {
        val cleanIp = entry.ip.trim()
        if (cleanIp.isEmpty()) return existing
        val latest = existing.firstOrNull()
        if (latest != null &&
            latest.ip == cleanIp &&
            latest.edgePop == entry.edgePop &&
            latest.countryCode == entry.countryCode &&
            latest.transport == entry.transport
        ) {
            return existing
        }
        return (listOf(entry.copy(ip = cleanIp)) + existing)
            .sortedByDescending { it.timestampEpochMs }
            .take(maxEntries.coerceAtLeast(1))
    }

    fun encode(entries: List<PublicIpHistoryEntry>): String =
        json.encodeToString(entries.take(MAX_ENTRIES))
}

data class ConnectivityEvent(
    val timestampEpochMs: Long,
    val summary: String,
    val isOnline: Boolean,
    val isVpnActive: Boolean = false,
)

/**
 * Bounded in-memory log formatter for connectivity transitions.
 */
object ConnectivityEventLog {
    const val MAX_EVENTS = 30

    fun append(
        existing: List<ConnectivityEvent>,
        event: ConnectivityEvent,
        maxEvents: Int = MAX_EVENTS,
    ): List<ConnectivityEvent> {
        val latest = existing.firstOrNull()
        if (latest != null &&
            latest.summary == event.summary &&
            latest.isOnline == event.isOnline &&
            latest.isVpnActive == event.isVpnActive
        ) {
            return existing
        }
        return (listOf(event) + existing).take(maxEvents.coerceAtLeast(1))
    }
}
