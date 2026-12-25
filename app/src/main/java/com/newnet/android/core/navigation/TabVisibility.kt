package com.newnet.android.core.navigation

/**
 * Pure Kotlin helper enforcing tab visibility rules while keeping at least one tab enabled.
 */
object TabVisibility {
    const val ROUTE_NETWORK = "network"
    const val ROUTE_DNS = "dns"
    const val ROUTE_TOOLS = "tools"

    val ORDERED_ROUTES: List<String> = listOf(ROUTE_NETWORK, ROUTE_DNS, ROUTE_TOOLS)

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

    fun resolveStartRoute(
        enabled: Set<String>,
        order: List<String> = ORDERED_ROUTES,
    ): String {
        val current = sanitize(enabled)
        return sanitizeOrder(order).first { it in current }
    }

    fun orderedEnabled(
        enabled: Set<String>,
        order: List<String> = ORDERED_ROUTES,
    ): List<String> {
        val current = sanitize(enabled)
        return sanitizeOrder(order).filter { it in current }
    }
}
