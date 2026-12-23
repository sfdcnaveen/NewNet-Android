package com.newnet.android.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KeepAwakeTimerTest {

    @Test
    fun formatsIndefiniteMinutesAndHours() {
        assertEquals("Indefinite", KeepAwakeTimer.formatRemaining(null))
        assertEquals("00:05", KeepAwakeTimer.formatRemaining(5))
        assertEquals("14:59", KeepAwakeTimer.formatRemaining(14 * 60 + 59))
        assertEquals("1:05:09", KeepAwakeTimer.formatRemaining(3600 + 5 * 60 + 9))
    }

    @Test
    fun computesAndExtendsDeadlinesAccurately() {
        val now = 1_000_000L
        assertEquals(0L, KeepAwakeTimer.computeEndEpochMs(0, now))
        val end15 = KeepAwakeTimer.computeEndEpochMs(15, now)
        assertEquals(now + 900_000L, end15)
        assertEquals(900, KeepAwakeTimer.computeRemainingSeconds(end15, now))
        assertNull(KeepAwakeTimer.computeRemainingSeconds(0L, now))
        assertEquals(0, KeepAwakeTimer.computeRemainingSeconds(end15, end15 + 5_000L))
        // Extending an active timer adds onto its remaining deadline
        assertEquals(end15 + 1_800_000L, KeepAwakeTimer.addMinutes(end15, 30, now))
        // Extending an indefinite timer starts from now
        assertEquals(now + 1_800_000L, KeepAwakeTimer.addMinutes(0L, 30, now))
    }

    @Test
    fun formatsAdditiveLabelsWhenTimedActive() {
        assertEquals("∞", KeepAwakeTimer.presetLabel(0, isTimedActive = false))
        assertEquals("∞", KeepAwakeTimer.presetLabel(0, isTimedActive = true))
        assertEquals("15m", KeepAwakeTimer.presetLabel(15, isTimedActive = false))
        assertEquals("+15m", KeepAwakeTimer.presetLabel(15, isTimedActive = true))
        assertEquals("+1h", KeepAwakeTimer.presetLabel(60, isTimedActive = true))
        assertEquals("+2h", KeepAwakeTimer.presetLabel(120, isTimedActive = true))
    }
}
