package com.newnet.android.data.repository

import android.content.Context
import com.newnet.android.NewNetApplication
import com.newnet.android.core.download.UrlValidator
import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.core.update.AppUpdateChecker
import com.newnet.android.data.network.HttpClientProvider
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Manages on-demand installation and initialization of the pure-Python `yt-dlp` zipapp
 * into `noBackupFilesDir/youtubedl-android/yt-dlp/yt-dlp` so the APK stays slim.
 * Downloads strictly from official `yt-dlp/yt-dlp` GitHub Releases with SHA-256 verification.
 */
object YtDlpInitializer {
    private const val LATEST_API_URL = "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest"
    private const val MIN_VALID_BINARY_BYTES = 100_000L
    private const val MAX_YTDLP_BYTES = 20L * 1024L * 1024L
    private val lock = Any()

    @Volatile
    private var engineInitialized = false

    fun binaryFile(context: Context): File =
        File(context.applicationContext.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")

    fun isInstalled(context: Context): Boolean {
        val file = binaryFile(context)
        return file.exists() && file.length() > MIN_VALID_BINARY_BYTES
    }

    fun ensureReady(context: Context) {
        val appContext = context.applicationContext
        if (!isInstalled(appContext)) {
            throw IllegalStateException("yt-dlp is not installed yet")
        }
        if (engineInitialized) return
        synchronized(lock) {
            if (engineInitialized) return
            YoutubeDL.getInstance().init(appContext)
            runCatching { FFmpeg.getInstance().init(appContext) }
            engineInitialized = true
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        onProgress: (Float) -> Unit = {},
    ): Result<String> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        runCatching {
            val metaReq = Request.Builder()
                .url(LATEST_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NewNet-Android")
                .get()
                .build()

            val (tag, binUrl, sumsUrl) = HttpClientProvider.client.newCall(metaReq).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                val json = JSONObject(resp.body.string())
                val tagName = json.optString("tag_name").trim()
                val assets = json.optJSONArray("assets") ?: throw IOException("No release assets found")
                var foundBin = ""
                var foundSums = ""
                for (i in 0 until assets.length()) {
                    val obj = assets.getJSONObject(i)
                    when (obj.optString("name")) {
                        "yt-dlp" -> foundBin = obj.optString("browser_download_url")
                        "SHA2-256SUMS" -> foundSums = obj.optString("browser_download_url")
                    }
                }
                if (tagName.isBlank() || foundBin.isBlank() || foundSums.isBlank()) {
                    throw IOException("Incomplete yt-dlp release metadata")
                }
                Triple(tagName, foundBin, foundSums)
            }

            if (!UrlValidator.isValidHttpsUrl(binUrl) || !AppUpdateChecker.isTrustedUpdateUrl(binUrl) ||
                !UrlValidator.isValidHttpsUrl(sumsUrl) || !AppUpdateChecker.isTrustedUpdateUrl(sumsUrl)
            ) {
                throw SecurityException("Untrusted yt-dlp download host")
            }

            onProgress(0.05f)
            val expectedSha = HttpClientProvider.client.newCall(
                Request.Builder().url(sumsUrl).header("User-Agent", "NewNet-Android").get().build(),
            ).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Checksum HTTP ${resp.code}")
                resp.body.string()
                    .lineSequence()
                    .firstOrNull { it.trim().endsWith(" yt-dlp") || it.trim().endsWith("*yt-dlp") }
                    ?.trim()
                    ?.substringBefore(' ')
                    ?.lowercase()
                    .orEmpty()
            }
            if (expectedSha.length != 64) {
                throw IOException("Missing SHA-256 checksum for yt-dlp")
            }

            val tmpFile = File(appContext.cacheDir, "ytdlp_download.tmp")
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                HttpClientProvider.client.newCall(
                    Request.Builder().url(binUrl).header("User-Agent", "NewNet-Android").get().build(),
                ).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Download HTTP ${resp.code}")
                    val total = resp.body.contentLength().coerceAtLeast(1L)
                    var readTotal = 0L
                    val buf = ByteArray(32 * 1024)
                    resp.body.byteStream().use { input ->
                        tmpFile.outputStream().use { out ->
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                digest.update(buf, 0, read)
                                out.write(buf, 0, read)
                                readTotal += read
                                if (readTotal > MAX_YTDLP_BYTES) {
                                    throw SecurityException("yt-dlp file exceeds safe size limit")
                                }
                                onProgress((0.1f + 0.85f * (readTotal.toFloat() / total)).coerceIn(0.1f, 0.95f))
                            }
                        }
                    }
                }

                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (actualSha != expectedSha) {
                    throw SecurityException("yt-dlp checksum mismatch")
                }

                val target = binaryFile(appContext)
                target.parentFile?.mkdirs()
                tmpFile.copyTo(target, overwrite = true)
                tmpFile.delete()

                val version = extractEmbeddedVersion(target.readBytes()) ?: tag
                synchronized(lock) {
                    YoutubeDL.getInstance().init(appContext)
                    runCatching { FFmpeg.getInstance().init(appContext) }
                    engineInitialized = true
                }
                val app = appContext as? NewNetApplication
                if (app != null) {
                    app.settingsStore.setYtdlpVersion(version)
                }
                onProgress(1f)
                version
            } finally {
                if (tmpFile.exists()) tmpFile.delete()
            }
        }.recoverCatching { err ->
            if (err is SecurityException) throw err
            throw IOException(FriendlyNetworkError.from(err), err)
        }
    }

    private fun extractEmbeddedVersion(bytes: ByteArray): String? {
        val magic = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        var start = -1
        for (i in 0..(bytes.size - 4)) {
            if (bytes[i] == magic[0] && bytes[i + 1] == magic[1] && bytes[i + 2] == magic[2] && bytes[i + 3] == magic[3]) {
                start = i
                break
            }
        }
        if (start < 0) return null
        return runCatching {
            ZipInputStream(ByteArrayInputStream(bytes, start, bytes.size - start)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.name == "yt_dlp/version.py") {
                        val text = zis.bufferedReader().readText()
                        return Regex("""__version__\s*=\s*['"]([^'"]+)['"]""").find(text)?.groupValues?.get(1)
                    }
                }
                null
            }
        }.getOrNull()
    }
}
