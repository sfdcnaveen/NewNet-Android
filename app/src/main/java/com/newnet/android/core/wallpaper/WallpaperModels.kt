package com.newnet.android.core.wallpaper

import kotlinx.serialization.Serializable

@Serializable
data class WallpaperExif(
    val camera: String? = null,
    val focalLength: String? = null,
    val aperture: String? = null,
    val shutterSpeed: String? = null,
    val iso: Int? = null,
) {
    fun summaryLabel(): String {
        return listOfNotNull(
            focalLength?.takeIf { it.isNotBlank() },
            aperture?.takeIf { it.isNotBlank() },
            shutterSpeed?.takeIf { it.isNotBlank() },
            iso?.let { "ISO $it" },
        ).joinToString(" · ")
    }
}

@Serializable
data class WallpaperItem(
    val id: String,
    val src: String,
    val width: Int = 0,
    val height: Int = 0,
    val aspectRatio: String? = null,
    val title: String? = null,
    val exif: WallpaperExif? = null,
    val createdAt: String? = null,
)

@Serializable
data class WallpaperPage(
    val photos: List<WallpaperItem> = emptyList(),
    val total: Int = 0,
    val hasMore: Boolean = false,
)

enum class WallpaperTarget(val label: String) {
    HOME("Home"),
    LOCK("Lock"),
    BOTH("Both"),
}
