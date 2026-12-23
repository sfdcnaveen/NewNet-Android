package com.newnet.android.core.scrobble

import java.security.MessageDigest

/**
 * Generates Last.fm API MD5 request signatures per the official specification:
 * sort all parameters (excluding "format" and "callback") alphabetically by key,
 * concatenate each key and value with no separator, append the shared secret,
 * and return the lowercase hexadecimal MD5 digest.
 */
object LastFmSigner {

    private val excludedKeys = setOf("format", "callback")

    fun buildSignatureString(params: Map<String, String>, apiSecret: String): String {
        val sb = StringBuilder()
        params.entries
            .filter { it.key !in excludedKeys }
            .sortedBy { it.key }
            .forEach { (key, value) ->
                sb.append(key).append(value)
            }
        sb.append(apiSecret)
        return sb.toString()
    }

    fun sign(params: Map<String, String>, apiSecret: String): String {
        val raw = buildSignatureString(params, apiSecret)
        return md5Hex(raw)
    }

    fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5")
            .digest(input.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (byte in digest) {
                val v = byte.toInt() and 0xFF
                append(HEX_CHARS[v ushr 4])
                append(HEX_CHARS[v and 0x0F])
            }
        }
    }

    private const val HEX_CHARS = "0123456789abcdef"
}
