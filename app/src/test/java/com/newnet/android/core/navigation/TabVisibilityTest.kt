package com.newnet.android.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabVisibilityTest {

    @Test
    fun enforcesAtLeastOneEnabledTab() {
        val onlyMusic = setOf(TabVisibility.ROUTE_MUSIC)
        assertFalse(TabVisibility.canDisable(onlyMusic, TabVisibility.ROUTE_MUSIC))
        assertTrue(TabVisibility.canDisable(onlyMusic, TabVisibility.ROUTE_NETWORK))
        assertEquals(onlyMusic, TabVisibility.toggle(onlyMusic, TabVisibility.ROUTE_MUSIC))
        assertEquals(setOf(TabVisibility.ROUTE_MUSIC, TabVisibility.ROUTE_NETWORK), TabVisibility.toggle(onlyMusic, TabVisibility.ROUTE_NETWORK))
    }

    @Test
    fun sanitizesEmptyAndResolvesStartRoute() {
        assertEquals(TabVisibility.DEFAULT_ENABLED, TabVisibility.sanitize(emptySet()))
        assertEquals(TabVisibility.ROUTE_DOWNLOADS, TabVisibility.resolveStartRoute(setOf(TabVisibility.ROUTE_MUSIC), hasSharedUrl = true))
        assertEquals(TabVisibility.ROUTE_WALLPAPERS, TabVisibility.resolveStartRoute(setOf(TabVisibility.ROUTE_WALLPAPERS), hasSharedUrl = false))
        assertEquals(TabVisibility.ROUTE_MUSIC, TabVisibility.resolveStartRoute(setOf(TabVisibility.ROUTE_NETWORK, TabVisibility.ROUTE_MUSIC), hasSharedUrl = false))
    }

    @Test
    fun reordersTabsSafelyAndRespectsOrder() {
        val initial = TabVisibility.ORDERED_ROUTES
        val movedUp = TabVisibility.moveUp(initial, TabVisibility.ROUTE_MUSIC)
        assertEquals(listOf("network", "downloads", "music", "torrents", "wallpapers"), movedUp)
        // Cannot move first item further up or last further down
        assertEquals(movedUp, TabVisibility.moveUp(movedUp, "network"))
        assertEquals(movedUp, TabVisibility.moveDown(movedUp, "wallpapers"))
        val movedDown = TabVisibility.moveDown(movedUp, "network")
        assertEquals(listOf("downloads", "network", "music", "torrents", "wallpapers"), movedDown)
        assertEquals(
            listOf("music", "wallpapers"),
            TabVisibility.orderedEnabled(setOf("wallpapers", "music"), movedDown),
        )
    }
}
