package com.newnet.android.core.network

import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

class FriendlyNetworkErrorTest {

    @Test
    fun mapsExceptionsToConcisePlainEnglish() {
        assertEquals("No internet", FriendlyNetworkError.from(UnknownHostException("api.github.com")))
        assertEquals("No internet", FriendlyNetworkError.from(ConnectException("Failed to connect")))
        assertEquals("Connection timed out", FriendlyNetworkError.from(SocketTimeoutException("timeout")))
        assertEquals("Secure connection failed", FriendlyNetworkError.from(SSLHandshakeException("cert")))
        assertEquals("No internet", FriendlyNetworkError.fromMessage("Unable to resolve host \"api.github.com\": No address associated with hostname"))
        assertEquals("Too many requests", FriendlyNetworkError.fromMessage("HTTP 429"))
        assertEquals("Network error", FriendlyNetworkError.fromMessage("Unexpected failure"))
    }
}
