package com.newnet.android.data.network

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.newnet.android.BuildConfig
import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.core.update.AppUpdateChecker
import com.newnet.android.core.update.AvailableAppUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

sealed class UpdateCheckResult {
    data class UpdateAvailable(val update: AvailableAppUpdate) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Failure(val message: String) : UpdateCheckResult()
}

class AppUpdateClient(
    private val context: Context,
    private val httpClient: OkHttpClient = HttpClientProvider.client,
) {
    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(AppUpdateChecker.LATEST_RELEASE_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "NewNet-Android/${BuildConfig.VERSION_NAME}")
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    // Repo has no published releases yet
                    return@withContext UpdateCheckResult.UpToDate
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Failure("HTTP ${response.code}")
                }
                val body = response.body.string()
                val update = AppUpdateChecker.parseAndCompare(
                    body,
                    BuildConfig.VERSION_NAME,
                    android.os.Build.SUPPORTED_ABIS.toList(),
                )
                if (update != null) {
                    UpdateCheckResult.UpdateAvailable(update)
                } else {
                    UpdateCheckResult.UpToDate
                }
            }
        }.getOrElse {
            UpdateCheckResult.Failure(FriendlyNetworkError.from(it))
        }
    }

    suspend fun downloadAndBuildInstallIntent(
        update: AvailableAppUpdate,
        onProgress: (Float) -> Unit,
    ): Result<Intent> = withContext(Dispatchers.IO) {
        val apkUrl = update.apkUrl
            ?: return@withContext Result.failure(IllegalStateException("No APK asset found"))
        if (!AppUpdateChecker.isTrustedUpdateUrl(apkUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Untrusted update host"))
        }

        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply {
                mkdirs()
                listFiles()?.forEach { old -> if (old.isFile) old.delete() }
            }
            val safeName = (update.apkFileName ?: "NewNet-${update.versionTag}.apk")
                .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
            val destFile = File(updatesDir, safeName)

            val request = Request.Builder()
                .url(apkUrl)
                .header("User-Agent", "NewNet-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val totalLength = response.body.contentLength().takeIf { it > 0L } ?: update.apkSizeBytes
                var downloaded = 0L
                val buffer = ByteArray(32 * 1024)

                response.body.byteStream().use { input ->
                    destFile.outputStream().use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (downloaded > MAX_APK_BYTES) {
                                throw IOException("Update exceeds safe size limit")
                            }
                            if (totalLength > 0L) {
                                onProgress((downloaded.toFloat() / totalLength).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile,
            )
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }.recoverCatching { err ->
            throw IOException(FriendlyNetworkError.from(err), err)
        }
    }

    companion object {
        private const val MAX_APK_BYTES = 250L * 1024L * 1024L
    }
}
