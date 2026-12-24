package com.newnet.android.core.navigation

/**
 * Pure Kotlin helper enforcing dynamic bottom-toolbar tab visibility rules:
 * users may hide any tab in Settings, while always keeping at least one tab enabled.
 */
object TabVisibility {
    const val ROUTE_NETWORK = "network"
    const val ROUTE_DOWNLOADS = "downloads"
    const val ROUTE_TORRENTS = "torrents"
    const val ROUTE_MUSIC = "music"
    const val ROUTE_WALLPAPERS = "wallpapers"

    val ORDERED_ROUTES: List<String> = listOf(
        ROUTE_NETWORK,
        ROUTE_DOWNLOADS,
        ROUTE_TORRENTS,
        ROUTE_MUSIC,
        ROUTE_WALLPAPERS,
    )

    val DEFAULT_ENABLED: Set<String> = ORDERED_ROUTES.toSet()

    fun sanitize(raw: Set<String>): Set<String> {
        val valid = raw.filterTo(LinkedHashSet()) { it in ORDERED_ROUTES }
        return if (valid.isEmpty()) DEFAULT_ENABLED else valid
    }

    fun canDisable(enabled: Set<String>, route: String): Boolean {
        val current = sanitize(enabled)
        return route !in current || current.size > 1
    }

    fun toggle(enabled: Set<String>, route: String): Set<String> {
        if (route !in ORDERED_ROUTES) return sanitize(enabled)
        val current = sanitize(enabled).toMutableSet()
        if (route in current) {
            if (current.size <= 1) return current
            current.remove(route)
        } else {
            current.add(route)
        }
        return current
    }

    fun sanitizeOrder(raw: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        raw.forEach { if (it in ORDERED_ROUTES) seen.add(it) }
        ORDERED_ROUTES.forEach { seen.add(it) }
        return seen.toList()
    }

    fun moveUp(order: List<String>, route: String): List<String> {
        val current = sanitizeOrder(order).toMutableList()
        val idx = current.indexOf(route)
        if (idx <= 0) return current
        current[idx] = current[idx - 1]
        current[idx - 1] = route
        return current
    }

    fun moveDown(order: List<String>, route: String): List<String> {
        val current = sanitizeOrder(order).toMutableList()
        val idx = current.indexOf(route)
        if (idx < 0 || idx >= current.lastIndex) return current
        current[idx] = current[idx + 1]
        current[idx + 1] = route
        return current
    }

    fun resolveStartRoute(
        enabled: Set<String>,
        hasSharedUrl: Boolean,
        order: List<String> = ORDERED_ROUTES,
    ): String {
        if (hasSharedUrl) return ROUTE_DOWNLOADS
        val current = sanitize(enabled)
        return when {
            ROUTE_MUSIC in current -> ROUTE_MUSIC
            else -> sanitizeOrder(order).first { it in current }
        }
    }

    fun orderedEnabled(
        enabled: Set<String>,
        order: List<String> = ORDERED_ROUTES,
    ): List<String> {
        val current = sanitize(enabled)
        return sanitizeOrder(order).filter { it in current }
    }
}
