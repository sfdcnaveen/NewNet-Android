package com.newnet.android.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTestHistoryTest {

    @Test
    fun appendSortAndCapsAtMaxEntries() {
        var list = emptyList<SpeedTestHistoryEntry>()
        repeat(25) { i ->
            list = SpeedTestHistory.append(
                list,
                SpeedTestHistoryEntry(
                    timestampEpochMs = 1_000L + i,
                    pingMs = 10L + i,
                    downloadMbps = 100.0 + i,
                    uploadMbps = 50.0 + i,
                ),
            )
        }
        assertEquals(SpeedTestHistory.MAX_ENTRIES, list.size)
        assertEquals(1_024L, list.first().timestampEpochMs)

        val roundTripped = SpeedTestHistory.decode(SpeedTestHistory.encode(list))
        assertEquals(list, roundTripped)
        assertTrue(SpeedTestHistory.decode("not json").isEmpty())
    }
}
