package com.newnet.android.core.scrobble

import org.junit.Assert.assertEquals
import org.junit.Test

class LastFmSignerTest {

    @Test
    fun buildSignatureString_sortsKeysAndExcludesFormatAndCallback() {
        val params = mapOf(
            "method" to "track.scrobble",
            "api_key" to "abc",
            "format" to "json",
            "callback" to "cb",
            "artist" to "Radiohead",
            "track" to "Creep",
        )
        val raw = LastFmSigner.buildSignatureString(params, "SECRET")
        assertEquals(
            "api_keyabcartistRadioheadmethodtrack.scrobbletrackCreepSECRET",
            raw,
        )
    }

    @Test
    fun sign_matchesKnownMd5Digest() {
        val params = mapOf(
            "api_key" to "key123",
            "method" to "auth.getMobileSession",
            "password" to "pass",
            "username" to "alice",
            "format" to "json",
        )
        val expected = LastFmSigner.md5Hex("api_keykey123methodauth.getMobileSessionpasswordpassusernamealicemysecret")
        assertEquals(expected, LastFmSigner.sign(params, "mysecret"))
        assertEquals(32, expected.length)
    }

    @Test
    fun md5Hex_matchesStandardVector() {
        assertEquals("5d41402abc4b2a76b9719d911017c592", LastFmSigner.md5Hex("hello"))
    }
}
