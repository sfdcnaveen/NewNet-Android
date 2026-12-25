package com.newnet.android.core.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabVisibilityTest {

    @Test
    fun enforcesAtLeastOneTabAndSanitizesRemovedRoutes() {
        val onlyNetwork = setOf(TabVisibility.ROUTE_NETWORK)
        assertFalse(TabVisibility.canDisable(onlyNetwork, TabVisibility.ROUTE_NETWORK))
        assertTrue(TabVisibility.canDisable(onlyNetwork, TabVisibility.ROUTE_DNS))
        assertTrue(TabVisibility.canDisable(onlyNetwork, TabVisibility.ROUTE_TOOLS))
        assertEquals(onlyNetwork, TabVisibility.toggle(onlyNetwork, TabVisibility.ROUTE_NETWORK))
        assertEquals(
            setOf(TabVisibility.ROUTE_NETWORK, TabVisibility.ROUTE_TOOLS),
            TabVisibility.toggle(onlyNetwork, TabVisibility.ROUTE_TOOLS),
        )
        assertEquals(TabVisibility.DEFAULT_ENABLED, TabVisibility.sanitize(emptySet()))
        assertEquals(
            onlyNetwork,
            TabVisibility.sanitize(setOf("music", "wallpapers", "downloads", "torrents", TabVisibility.ROUTE_NETWORK)),
        )
        assertEquals(TabVisibility.ROUTE_NETWORK, TabVisibility.resolveStartRoute(TabVisibility.DEFAULT_ENABLED))
        assertEquals(
            listOf(TabVisibility.ROUTE_NETWORK, TabVisibility.ROUTE_DNS, TabVisibility.ROUTE_TOOLS),
            TabVisibility.orderedEnabled(setOf("downloads", "tools", "dns", "network")),
        )
    }
}
