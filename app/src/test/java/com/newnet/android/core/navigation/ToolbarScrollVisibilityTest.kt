package com.newnet.android.core.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolbarScrollVisibilityTest {

    @Test
    fun startsVisibleAndIgnoresSmallJitter() {
        val state = ToolbarScrollVisibility(hideThresholdPx = 48f, showThresholdPx = 20f)
        assertTrue(state.isVisible)
        assertTrue(state.onScroll(-12f))
        assertTrue(state.onScroll(5f))
        assertTrue(state.onScroll(-20f))
        assertTrue(state.isVisible)
    }

    @Test
    fun hidesOnDownwardScrollAndShowsImmediatelyOnUpwardScroll() {
        val state = ToolbarScrollVisibility(hideThresholdPx = 48f, showThresholdPx = 20f)
        assertTrue(state.onScroll(-30f))
        assertFalse(state.onScroll(-25f)) // cumulative -55 <= -48 -> hides

        // Small upward scroll jitter stays hidden
        assertFalse(state.onScroll(10f))
        // Deliberate upward scroll brings it right back even if less than hide threshold
        assertTrue(state.onScroll(12f)) // cumulative +22 >= +20 -> shows
    }

    @Test
    fun reversingDirectionClearsAccumulatorSoUpwardSwipeNeverStalls() {
        val state = ToolbarScrollVisibility(hideThresholdPx = 48f, showThresholdPx = 20f)
        assertFalse(state.onScroll(-200f)) // deep downward scroll
        // Even a single small upward flick after a huge downward fling must restore immediately
        assertTrue(state.onScroll(25f))
    }

    @Test
    fun resetAlwaysRestoresVisibilityAndClearsAccumulatedDelta() {
        val state = ToolbarScrollVisibility(hideThresholdPx = 48f, showThresholdPx = 20f)
        assertFalse(state.onScroll(-100f))
        assertTrue(state.reset())
        assertTrue(state.isVisible)
        // Small delta after reset must not immediately re-hide
        assertTrue(state.onScroll(-20f))
    }

    @Test
    fun ignoresZeroAndNonFiniteDeltas() {
        val state = ToolbarScrollVisibility(hideThresholdPx = 48f, showThresholdPx = 20f)
        assertTrue(state.onScroll(0f))
        assertTrue(state.onScroll(Float.NaN))
        assertTrue(state.onScroll(Float.NEGATIVE_INFINITY))
        assertFalse(state.onScroll(-60f))
        assertFalse(state.onScroll(Float.POSITIVE_INFINITY))
    }
}
