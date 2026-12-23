package com.newnet.android.core.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlValidatorTest {

    @Test
    fun acceptsValidHttpsUrls() {
        assertTrue(UrlValidator.isValidHttpsUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(UrlValidator.isValidHttpsUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertTrue(UrlValidator.isValidHttpsUrl("https://api.listenbrainz.org/1/validate-token"))
    }

    @Test
    fun rejectsHttpCredentialsLocalhostAndPrivateIps() {
        assertFalse(UrlValidator.isValidHttpsUrl("http://example.com/video"))
        assertFalse(UrlValidator.isValidHttpsUrl("file:///etc/passwd"))
        assertFalse(UrlValidator.isValidHttpsUrl("https://user:pass@example.com/video"))
        assertFalse(UrlValidator.isValidHttpsUrl("https://localhost/video"))
        assertFalse(UrlValidator.isValidHttpsUrl("https://127.0.0.1/video"))
        assertFalse(UrlValidator.isValidHttpsUrl("https://192.168.1.10/video"))
        assertFalse(UrlValidator.isValidHttpsUrl("https://10.0.0.1/video"))
    }

    @Test
    fun extractsFirstHttpsUrlFromShareText() {
        val shared = "Check this out: https://youtu.be/abc123?t=5! Amazing track"
        assertEquals("https://youtu.be/abc123?t=5", UrlValidator.extractFirstHttpsUrl(shared))
        assertNull(UrlValidator.extractFirstHttpsUrl("No links here http://insecure.example"))
    }

    @Test
    fun validatesTrustedUpdateChannels() {
        assertTrue(UrlValidator.isTrustedUpdateChannel("stable"))
        assertTrue(UrlValidator.isTrustedUpdateChannel("nightly"))
        assertFalse(UrlValidator.isTrustedUpdateChannel("http://evil.example/fork"))
    }
}
