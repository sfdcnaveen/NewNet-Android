package com.newnet.android.core.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrimRangeTest {

    @Test
    fun formatAndParseTimestamps() {
        assertEquals("00:30", TrimRange.formatTimestamp(30))
        assertEquals("01:05", TrimRange.formatTimestamp(65))
        assertEquals("1:01:01", TrimRange.formatTimestamp(3661))

        assertEquals(30, TrimRange.parseTimestamp("00:30"))
        assertEquals(90, TrimRange.parseTimestamp("1:30"))
        assertEquals(3661, TrimRange.parseTimestamp("1:01:01"))
        assertNull(TrimRange.parseTimestamp("1:99"))
        assertNull(TrimRange.parseTimestamp("bad"))
    }

    @Test
    fun validatesAndBuildsSectionArgs() {
        assertTrue(TrimRange.FULL.isValid())
        assertNull(TrimRange.FULL.toSectionArg())
        assertEquals("*00:00-00:30", TrimRange.FIRST_30S.toSectionArg())
        assertEquals("*00:00-01:00", TrimRange.FIRST_60S.toSectionArg())
        assertFalse(TrimRange(startSeconds = 30, endSeconds = 10).isValid())
        assertFalse(TrimRange(startSeconds = -1, endSeconds = 10).isValid())
    }
}
