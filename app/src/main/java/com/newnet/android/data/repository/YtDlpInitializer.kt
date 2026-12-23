package com.newnet.android.data.repository

import android.content.Context
import com.newnet.android.BuildConfig
import com.newnet.android.NewNetApplication
import com.newnet.android.R
import com.newnet.android.core.update.AppUpdateChecker
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * Thread-safe initializer ensuring yt-dlp and FFmpeg are ready and that an app update
 * bundling a newer `res/raw/ytdlp` automatically replaces an older cached binary
 * without downgrading a newer user-updated binary.
 */
object YtDlpInitializer {
    private val lock = Any()

    @Volatile
    private var initialized = false

    fun ensureReady(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        synchronized(lock) {
            if (initialized) return
            YoutubeDL.getInstance().init(appContext)
            runCatching { FFmpeg.getInstance().init(appContext) }
            upgradeFromBundleIfNewer(appContext)
            initialized = true
        }
    }

    private fun upgradeFromBundleIfNewer(appContext: Context) {
        val bundled = BuildConfig.BUNDLED_YTDLP_VERSION.trim()
        if (bundled.isEmpty()) return
        val installed = runCatching { YoutubeDL.getInstance().version(appContext).orEmpty().trim() }
            .getOrDefault("")

        val shouldReplace = installed.isEmpty() || AppUpdateChecker.isNewerVersion(bundled, installed)
        if (shouldReplace) {
            runCatching {
                val ytdlpFile = File(appContext.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")
                ytdlpFile.parentFile?.mkdirs()
                appContext.resources.openRawResource(R.raw.ytdlp).use { input ->
                    ytdlpFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }

        val currentVersion = runCatching {
            val detected = YoutubeDL.getInstance().version(appContext).orEmpty().trim()
            if (shouldReplace || detected.isEmpty()) bundled else detected
        }.getOrDefault(bundled)

        val app = appContext as? NewNetApplication ?: return
        runCatching {
            runBlocking {
                app.settingsStore.setYtdlpVersion(currentVersion)
            }
        }
    }
}
