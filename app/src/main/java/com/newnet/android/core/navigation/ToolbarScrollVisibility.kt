package com.newnet.android.core.navigation

/**
 * Pure Kotlin state machine controlling the floating bottom navigation bar's scroll visibility.
 *
 * Uses directional accumulated deltas (with hysteresis) so:
 * - deliberate downward scrolling hides the toolbar cleanly,
 * - deliberate upward scrolling ALWAYS brings it back immediately (even if a top bar consumes
 *   part of the scroll delta or the list has little remaining travel),
 * - small finger jitter is ignored, and
 * - switching tabs or reaching the top always resets it to visible.
 */
class ToolbarScrollVisibility(
    private val hideThresholdPx: Float = 48f,
    private val showThresholdPx: Float = 20f,
) {
    var isVisible: Boolean = true
        private set

    private var accumulatedDeltaY: Float = 0f

    /**
     * Feeds a vertical scroll delta in pixels (Android NestedScroll convention:
     * negative `deltaY` = scrolling down toward later content;
     * positive `deltaY` = scrolling up toward the top).
     *
     * Returns the updated [isVisible] state.
     */
    fun onScroll(deltaY: Float): Boolean {
        if (deltaY == 0f || !deltaY.isFinite()) return isVisible

        // Reset accumulator whenever scroll direction reverses so opposing swipes respond immediately.
        if ((deltaY > 0f && accumulatedDeltaY < 0f) || (deltaY < 0f && accumulatedDeltaY > 0f)) {
            accumulatedDeltaY = 0f
        }
        accumulatedDeltaY += deltaY

        if (accumulatedDeltaY <= -hideThresholdPx && isVisible) {
            isVisible = false
            accumulatedDeltaY = 0f
        } else if (accumulatedDeltaY >= showThresholdPx && !isVisible) {
            isVisible = true
            accumulatedDeltaY = 0f
        }
        return isVisible
    }

    /** Forces the toolbar visible and clears accumulated scroll deltas (e.g., on tab switch). */
    fun reset(): Boolean {
        accumulatedDeltaY = 0f
        isVisible = true
        return true
    }
}
