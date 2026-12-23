package com.newnet.android.core.wallpaper

import com.newnet.android.core.download.UrlValidator
import kotlinx.serialization.json.Json

/**
 * Pure URL transform & response parsing helpers for NaveenPhotographyPortfolio API.
 * Strictly enforces HTTPS URLs.
 */
object WallpaperUrlBuilder {

    const val DEFAULT_API_BASE = "https://naveen-photography-portfolio.vercel.app"
    private const val CLOUDINARY_MARKER = "/image/upload/"
    private val json = Json { ignoreUnknownKeys = true }

    fun buildPageUrl(offset: Int, limit: Int): String {
        val safeOffset = offset.coerceAtLeast(0)
        val safeLimit = limit.coerceIn(1, 60)
        return "$DEFAULT_API_BASE/api/photos?offset=$safeOffset&limit=$safeLimit"
    }

    fun buildResponsiveUrl(src: String, width: Int): String? {
        val clean = src.trim()
        if (!UrlValidator.isValidHttpsUrl(clean)) return null
        val idx = clean.indexOf(CLOUDINARY_MARKER)
        if (idx == -1) return clean

        val prefix = clean.substring(0, idx + CLOUDINARY_MARKER.length)
        val rest = clean.substring(idx + CLOUDINARY_MARKER.length)
        if (rest.startsWith("f_") || rest.startsWith("q_") || rest.startsWith("w_") || rest.startsWith("c_")) {
            return clean
        }
        val safeWidth = width.coerceIn(200, 2400)
        return "${prefix}f_auto,q_auto,w_${safeWidth},c_limit/$rest"
    }

    fun buildOriginalUrl(src: String): String? {
        val clean = src.trim()
        return if (UrlValidator.isValidHttpsUrl(clean)) clean else null
    }

    fun parsePage(rawJson: String): WallpaperPage? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val decoded = json.decodeFromString<WallpaperPage>(rawJson)
            decoded.copy(
                photos = decoded.photos.filter { UrlValidator.isValidHttpsUrl(it.src) },
            )
        }.getOrNull()
    }
}
