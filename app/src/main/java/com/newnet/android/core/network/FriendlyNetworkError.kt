package com.newnet.android.core.network

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Pure Kotlin helper turning verbose Java/OkHttp network exceptions into concise,
 * user-friendly messages without exposing raw hostnames or internal stack details.
 */
object FriendlyNetworkError {

    fun from(throwable: Throwable?): String {
        if (throwable == null) return "Network error"
        if (throwable is UnknownHostException ||
            throwable is ConnectException ||
            throwable is NoRouteToHostException
        ) {
            return "No internet"
        }
        if (throwable is SocketTimeoutException) {
            return "Connection timed out"
        }
        if (throwable is SSLException) {
            return "Secure connection failed"
        }
        return fromMessage(throwable.message)
    }

    fun fromMessage(raw: String?): String {
        val msg = raw?.lowercase().orEmpty()
        if (msg.isBlank()) return "Network error"
        return when {
            "unable to resolve host" in msg ||
                "no address associated" in msg ||
                "unknownhost" in msg ||
                "failed to connect" in msg ||
                "network is unreachable" in msg ||
                "no route to host" in msg ||
                "enetunreach" in msg ||
                "econnrefused" in msg -> "No internet"
            "timed out" in msg || "timeout" in msg -> "Connection timed out"
            "ssl" in msg || "certificate" in msg || "trust anchor" in msg -> "Secure connection failed"
            "http 404" in msg -> "Not found"
            "http 429" in msg -> "Too many requests"
            msg.startsWith("http ") -> "Server error"
            else -> "Network error"
        }
    }
}
