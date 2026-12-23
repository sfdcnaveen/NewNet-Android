package com.newnet.android.data.repository

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.newnet.android.core.wallpaper.WallpaperItem
import com.newnet.android.core.wallpaper.WallpaperPage
import com.newnet.android.core.wallpaper.WallpaperUrlBuilder
import com.newnet.android.data.network.WallpaperClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class PreparedWallpaper(
    val contentUri: Uri,
    val mimeType: String,
)

/**
 * Fetches untouched original wallpapers from NaveenPhotographyPortfolio and hands them
 * directly to Android's native wallpaper setter (no in-app cropping or re-encoding).
 */
class WallpaperRepository(
    private val context: Context,
    private val client: WallpaperClient = WallpaperClient(),
) {
    suspend fun fetchPage(offset: Int, limit: Int = WallpaperClient.PAGE_SIZE): Result<WallpaperPage> {
        return client.fetchPage(offset, limit)
    }

    /**
     * Downloads the original image untouched into cacheDir/wallpapers and returns a
     * FileProvider content:// URI ready for WallpaperManager.getCropAndSetWallpaperIntent().
     */
    suspend fun prepareForSystemWallpaper(item: WallpaperItem): Result<PreparedWallpaper> =
        withContext(Dispatchers.IO) {
            val url = WallpaperUrlBuilder.buildOriginalUrl(item.src)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid wallpaper URL"))

            val bytes = client.downloadBytes(url).getOrElse { return@withContext Result.failure(it) }

            runCatching {
                val (ext, mimeType) = resolveImageType(url)
                val cacheDir = File(context.cacheDir, "wallpapers").apply { mkdirs() }
                pruneOldCacheFiles(cacheDir)

                val safeId = item.id.take(32).replace(Regex("[^a-zA-Z0-9_-]"), "_")
                val targetFile = File(cacheDir, "wallpaper_$safeId.$ext")
                targetFile.writeBytes(bytes)

                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    targetFile,
                )
                PreparedWallpaper(contentUri = contentUri, mimeType = mimeType)
            }
        }

    suspend fun saveToGallery(item: WallpaperItem): Result<Unit> = withContext(Dispatchers.IO) {
        val url = WallpaperUrlBuilder.buildOriginalUrl(item.src)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid wallpaper URL"))

        val bytes = client.downloadBytes(url).getOrElse { return@withContext Result.failure(it) }

        runCatching {
            val (ext, mimeType) = resolveImageType(url)
            val safeId = item.id.take(32).replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val fileName = "newnet_$safeId.$ext"

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NewNet Wallpapers")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: error("Unable to save image")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                } ?: error("Unable to open output stream")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                }
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        }
    }

    private fun resolveImageType(url: String): Pair<String, String> {
        val ext = url.substringBefore('?').substringAfterLast('.', "jpg").lowercase().let {
            if (it in setOf("jpg", "jpeg", "png", "webp")) it else "jpg"
        }
        val mime = when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        return ext to mime
    }

    private fun pruneOldCacheFiles(dir: File) {
        val cutoffMs = System.currentTimeMillis() - CACHE_MAX_AGE_MS
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoffMs) {
                file.delete()
            }
        }
    }

    companion object {
        private const val CACHE_MAX_AGE_MS = 24L * 60L * 60L * 1000L
    }
}
