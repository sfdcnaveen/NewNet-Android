package com.newnet.android.core.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperUrlBuilderTest {

    @Test
    fun buildResponsiveUrl_injectsCloudinaryTransformWithoutStacking() {
        val original = "https://res.cloudinary.com/aadimthe/image/upload/v1797957268/naveen-portfolio/sample.jpg"
        val thumb = WallpaperUrlBuilder.buildResponsiveUrl(original, width = 640)
        assertEquals(
            "https://res.cloudinary.com/aadimthe/image/upload/f_auto,q_auto,w_640,c_limit/v1797957268/naveen-portfolio/sample.jpg",
            thumb,
        )
        // Must not double-stack transforms
        assertEquals(thumb, WallpaperUrlBuilder.buildResponsiveUrl(thumb!!, width = 640))
    }

    @Test
    fun rejectsInsecureHttpUrls() {
        assertNull(WallpaperUrlBuilder.buildResponsiveUrl("http://res.cloudinary.com/test/image/upload/a.jpg", 640))
        assertNull(WallpaperUrlBuilder.buildOriginalUrl("http://example.com/a.jpg"))
    }

    @Test
    fun parsePage_filtersOutNonHttpsItems() {
        val raw = """
            {
              "photos": [
                {"id": "1", "src": "https://res.cloudinary.com/aadimthe/image/upload/v1/ok.jpg", "width": 3024, "height": 4032},
                {"id": "2", "src": "http://insecure.example/bad.jpg", "width": 1000, "height": 1000}
              ],
              "total": 2,
              "hasMore": false
            }
        """.trimIndent()
        val page = WallpaperUrlBuilder.parsePage(raw)
        assertNotNull(page)
        assertEquals(1, page!!.photos.size)
        assertEquals("1", page.photos[0].id)
        assertTrue(page.total == 2)
    }

    @Test
    fun exifSummaryFormatsPresentFields() {
        val exif = WallpaperExif(
            camera = "iPhone 13 Pro Max",
            focalLength = "134mm",
            aperture = "f/2.8",
            shutterSpeed = "1/280s",
            iso = 32,
        )
        assertEquals("134mm · f/2.8 · 1/280s · ISO 32", exif.summaryLabel())
    }
}
