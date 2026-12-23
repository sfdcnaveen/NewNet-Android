package com.newnet.android.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import com.newnet.android.MainActivity
import com.newnet.android.NewNetApplication
import com.newnet.android.R
import com.newnet.android.core.download.DownloadCommandBuilder
import com.newnet.android.core.download.DownloadFormat
import com.newnet.android.core.download.DownloadSpec
import com.newnet.android.core.download.DownloadStatusFormatter
import com.newnet.android.core.download.MediaInfoParser
import com.newnet.android.core.download.SealDownloadOptions
import com.newnet.android.core.download.TrimRange
import com.newnet.android.core.download.UrlValidator
import com.newnet.android.data.network.HttpClientProvider
import com.newnet.android.data.repository.PersistedSealOptions
import com.newnet.android.data.repository.YtDlpInitializer
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val dao by lazy { (application as NewNetApplication).database.downloadDao() }
    private val notificationManager by lazy { getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }
    private val json = Json { ignoreUnknownKeys = true }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val id = intent.getLongExtra(EXTRA_DOWNLOAD_ID, -1L)
                if (id > 0L) {
                    promoteForeground("Preparing download…", 0, true)
                    startDownload(id)
                }
            }
            ACTION_CANCEL -> {
                val id = intent.getLongExtra(EXTRA_DOWNLOAD_ID, -1L)
                if (id > 0L) {
                    cancelDownload(id)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        activeJobs.keys.toList().forEach { id ->
            runCatching { YoutubeDL.getInstance().destroyProcessById(processId(id)) }
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun startDownload(downloadId: Long) {
        if (activeJobs.containsKey(downloadId)) return

        val job = scope.launch {
            var workDir: File? = null
            try {
                val entry = dao.getById(downloadId) ?: return@launch
                val currentTitle = AtomicReference(entry.title)
                val initialThumb = entry.thumbnailUrl?.takeIf { it.isNotBlank() }
                    ?: DownloadStatusFormatter.instantThumbnailUrl(entry.url)
                val currentThumb = AtomicReference<String?>(initialThumb)
                if (entry.thumbnailUrl.isNullOrBlank() && !initialThumb.isNullOrBlank()) {
                    dao.updateMetadata(downloadId, entry.title, initialThumb)
                }

                dao.updateProgress(downloadId, "RUNNING", 0f, "Preparing…")
                com.newnet.android.widget.YtDlpWidgetProvider.refreshAll(applicationContext)
                ensureYtDlpInitialized()

                // Fetch real title & thumbnail in parallel so the card shows them before download completes.
                val needsMeta = entry.thumbnailUrl.isNullOrBlank() ||
                    entry.title == Uri.parse(entry.url).host ||
                    entry.title.startsWith("http")
                if (needsMeta) {
                    scope.launch {
                        val resolved = resolveQuickMetadata(entry.url, entry.title, currentThumb.get())
                        if (resolved != null) {
                            currentTitle.set(resolved.first)
                            if (!resolved.second.isNullOrBlank()) {
                                currentThumb.set(resolved.second)
                            }
                            dao.updateMetadata(downloadId, resolved.first, resolved.second)
                        }
                    }
                }

                val format = runCatching { DownloadFormat.valueOf(entry.format) }.getOrDefault(DownloadFormat.VIDEO)
                val sealOptions = entry.optionsJson?.let { raw ->
                    runCatching { json.decodeFromString<PersistedSealOptions>(raw).toDomain() }.getOrNull()
                } ?: SealDownloadOptions()

                workDir = File(cacheDir, "downloads/$downloadId").apply {
                    deleteRecursively()
                    mkdirs()
                }
                val archiveFile = File(filesDir, "ytdlp_archive.txt")
                val spec = DownloadSpec(
                    url = entry.url,
                    format = format,
                    outputDir = workDir.absolutePath,
                    trimRange = TrimRange(entry.trimStartSec, entry.trimEndSec),
                    options = sealOptions,
                    archiveFilePath = archiveFile.absolutePath,
                )

                val args = DownloadCommandBuilder.buildArgs(spec)
                val request = YoutubeDLRequest(spec.url)
                args.forEach { (flag, values) ->
                    if (values.isEmpty()) {
                        request.addOption(flag)
                    } else {
                        values.forEach { value -> request.addOption(flag, value) }
                    }
                }

                dao.updateProgress(downloadId, "RUNNING", 0f, "Preparing…")
                var lastUpdateMs = 0L

                YoutubeDL.getInstance().execute(
                    request = request,
                    processId = processId(downloadId),
                ) { progress, etaInSeconds, line ->
                    val now = System.currentTimeMillis()
                    if (now - lastUpdateMs >= 300L) {
                        lastUpdateMs = now
                        val fraction = (progress / 100f).coerceIn(0f, 1f)
                        val cleanStatus = DownloadStatusFormatter.formatProgressStatus(progress, etaInSeconds, line)
                        scope.launch {
                            dao.updateProgress(downloadId, "RUNNING", fraction, cleanStatus)
                        }
                        notificationManager.notify(
                            NOTIFICATION_ID,
                            buildNotification(currentTitle.get(), progress.toInt().coerceIn(0, 100), progress <= 0f, downloadId),
                        )
                    }
                }

                val outputFiles = workDir.walkTopDown()
                    .filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                    .sortedBy { it.name }
                    .toList()

                if (outputFiles.isEmpty()) error("No output file produced")

                // Export every output file (handles playlists, split-by-chapters, subtitles, thumbnails)
                var primaryUri: Uri? = null
                var exportedCount = 0
                for (outFile in outputFiles) {
                    val uri = exportToMediaStore(outFile, format)
                    if (uri != null) {
                        exportedCount++
                        if (primaryUri == null && !isSidecarFile(outFile)) {
                            primaryUri = uri
                        }
                    }
                }
                if (primaryUri == null) primaryUri = outputFiles.firstOrNull()?.let { exportToMediaStore(it, format) }

                val mainFile = outputFiles.firstOrNull { !isSidecarFile(it) } ?: outputFiles.first()
                val displayTitle = if (exportedCount > 1 && sealOptions.downloadPlaylist) {
                    "${currentTitle.get()} ($exportedCount files)"
                } else {
                    mainFile.nameWithoutExtension.ifBlank { currentTitle.get() }
                }

                val savedThumb = currentThumb.get()?.takeIf { it.isNotBlank() }
                    ?: extractLocalThumbnailUri(downloadId, mainFile, format)

                dao.markCompleted(
                    id = downloadId,
                    status = "COMPLETED",
                    title = displayTitle,
                    thumbnailUrl = savedThumb,
                    outputUri = primaryUri?.toString(),
                    filePath = primaryUri?.toString() ?: mainFile.absolutePath,
                )
                com.newnet.android.widget.YtDlpWidgetProvider.refreshAll(applicationContext)

                if (format == DownloadFormat.RINGTONE && primaryUri != null) {
                    runCatching {
                        if (android.provider.Settings.System.canWrite(this@DownloadService)) {
                            RingtoneManager.setActualDefaultRingtoneUri(
                                this@DownloadService,
                                RingtoneManager.TYPE_RINGTONE,
                                primaryUri,
                            )
                        }
                    }
                }

                notificationManager.notify(
                    NOTIFICATION_ID + downloadId.toInt(),
                    buildCompleteNotification(displayTitle, format.label),
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                dao.markFailed(downloadId, "CANCELLED", null)
            } catch (t: Throwable) {
                android.util.Log.e("DownloadService", "Download $downloadId failed", t)
                dao.markFailed(downloadId, "FAILED", t.message?.take(160) ?: t.javaClass.simpleName)
                com.newnet.android.widget.YtDlpWidgetProvider.refreshAll(applicationContext)
            } finally {
                // Always clean up temporary download files even on failure or cancellation.
                runCatching { workDir?.deleteRecursively() }
                activeJobs.remove(downloadId)
                if (activeJobs.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        activeJobs[downloadId] = job
    }

    private fun isSidecarFile(file: File): Boolean {
        val ext = file.extension.lowercase()
        return ext in setOf("srt", "vtt", "ass", "lrc", "png", "jpg", "jpeg", "webp")
    }

    /**
     * Fetches title and thumbnail quickly via YouTube oEmbed (fast, ~150ms) or falls back
     * to a lightweight yt-dlp JSON lookup for other platforms.
     */
    private fun resolveQuickMetadata(
        url: String,
        fallbackTitle: String,
        fallbackThumb: String?,
    ): Pair<String, String?>? {
        if (DownloadStatusFormatter.isYouTubeUrl(url)) {
            val oembed = runCatching {
                val encoded = URLEncoder.encode(url, "UTF-8")
                val request = Request.Builder()
                    .url("https://www.youtube.com/oembed?url=$encoded&format=json")
                    .header("User-Agent", "Mozilla/5.0 (Android)")
                    .get()
                    .build()
                HttpClientProvider.client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val jsonObj = JSONObject(resp.body.string())
                    val title = jsonObj.optString("title").trim()
                    val thumb = jsonObj.optString("thumbnail_url").trim()
                        .takeIf { UrlValidator.isValidHttpsUrl(it) }
                    if (title.isNotBlank()) title to (thumb ?: fallbackThumb) else null
                }
            }.getOrNull()
            if (oembed != null) return oembed
        }

        return runCatching {
            val infoReq = YoutubeDLRequest(url).apply {
                addOption("--dump-single-json")
                addOption("--skip-download")
                addOption("--no-playlist")
                addOption("-R", "1")
                addOption("--socket-timeout", "6")
            }
            val resp = YoutubeDL.getInstance().execute(infoReq, "newnet_meta_${url.hashCode()}")
            val summary = MediaInfoParser.parse(resp.out) ?: return@runCatching null
            val title = summary.title.ifBlank { fallbackTitle }
            val thumb = summary.thumbnail?.takeIf { UrlValidator.isValidHttpsUrl(it) } ?: fallbackThumb
            title to thumb
        }.getOrNull()
    }

    /**
     * Extracts and caches a local JPEG thumbnail from a completed video or image file so
     * completed history rows always display real artwork even offline.
     */
    private fun extractLocalThumbnailUri(downloadId: Long, file: File, format: DownloadFormat): String? {
        if (!file.exists()) return null
        val thumbsDir = File(filesDir, "thumbnails").apply { mkdirs() }
        val thumbFile = File(thumbsDir, "dl_$downloadId.jpg")
        return runCatching {
            when (format) {
                DownloadFormat.GIF -> {
                    file.copyTo(thumbFile, overwrite = true)
                    Uri.fromFile(thumbFile).toString()
                }
                DownloadFormat.VIDEO -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(file.absolutePath)
                        val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: retriever.frameAtTime
                        if (frame != null) {
                            thumbFile.outputStream().use { out ->
                                frame.compress(Bitmap.CompressFormat.JPEG, 82, out)
                            }
                            frame.recycle()
                            Uri.fromFile(thumbFile).toString()
                        } else {
                            null
                        }
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
                else -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(file.absolutePath)
                        val art = retriever.embeddedPicture
                        if (art != null && art.isNotEmpty()) {
                            thumbFile.writeBytes(art)
                            Uri.fromFile(thumbFile).toString()
                        } else {
                            null
                        }
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            }
        }.getOrNull()
    }

    private fun cancelDownload(downloadId: Long) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId(downloadId)) }
        activeJobs.remove(downloadId)?.cancel()
        scope.launch {
            dao.markFailed(downloadId, "CANCELLED", null)
            if (activeJobs.isEmpty()) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun ensureYtDlpInitialized() {
        YtDlpInitializer.ensureReady(applicationContext)
    }

    private fun exportToMediaStore(file: File, format: DownloadFormat): Uri? {
        val resolver = contentResolver
        val ext = file.extension.lowercase()
        val (collection, mimeType, relativePath) = when {
            ext in setOf("png", "jpg", "jpeg", "webp") -> Triple(
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "image/${if (ext == "jpg") "jpeg" else ext}",
                "${Environment.DIRECTORY_PICTURES}/NewNet",
            )
            ext in setOf("srt", "vtt", "ass", "lrc") -> Triple(
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "text/plain",
                "${Environment.DIRECTORY_DOWNLOADS}/NewNet",
            )
            format == DownloadFormat.VIDEO -> Triple(
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                if (ext == "mkv") "video/x-matroska" else "video/mp4",
                "${Environment.DIRECTORY_MOVIES}/NewNet",
            )
            format == DownloadFormat.AUDIO_MP3 -> Triple(
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "audio/mpeg",
                "${Environment.DIRECTORY_MUSIC}/NewNet",
            )
            format == DownloadFormat.AUDIO_M4A -> Triple(
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "audio/mp4",
                "${Environment.DIRECTORY_MUSIC}/NewNet",
            )
            format == DownloadFormat.AUDIO_OPUS -> Triple(
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "audio/opus",
                "${Environment.DIRECTORY_MUSIC}/NewNet",
            )
            format == DownloadFormat.RINGTONE -> Triple(
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "audio/mp4",
                "${Environment.DIRECTORY_RINGTONES}/NewNet",
            )
            else -> Triple(
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "image/gif",
                "${Environment.DIRECTORY_PICTURES}/NewNet",
            )
        }

        val safeDisplayName = file.name.replace(Regex("""[/\\:*?"<>|]"""), "_").take(180)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, safeDisplayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            if (format == DownloadFormat.RINGTONE && !isSidecarFile(file)) {
                put(MediaStore.Audio.Media.IS_RINGTONE, 1)
                put(MediaStore.Audio.Media.IS_MUSIC, 0)
            }
        }

        val uri = resolver.insert(collection, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            uri
        }.onFailure {
            resolver.delete(uri, null, null)
        }.getOrNull()
    }

    private fun promoteForeground(title: String, progress: Int, indeterminate: Boolean) {
        val notification = buildNotification(title, progress, indeterminate, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(
        title: String,
        progress: Int,
        indeterminate: Boolean,
        downloadId: Long?,
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, NewNetApplication.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(if (indeterminate) "Downloading…" else "$progress%")
            .setProgress(100, progress, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)

        if (downloadId != null) {
            val cancelIntent = PendingIntent.getService(
                this,
                downloadId.toInt(),
                Intent(this, DownloadService::class.java).apply {
                    action = ACTION_CANCEL
                    putExtra(EXTRA_DOWNLOAD_ID, downloadId)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(0, "Cancel", cancelIntent)
        }
        return builder.build()
    }

    private fun buildCompleteNotification(title: String, formatLabel: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, NewNetApplication.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle("Saved · $formatLabel")
            .setContentText(title)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
    }

    private fun processId(downloadId: Long) = "newnet_dl_$downloadId"

    companion object {
        const val ACTION_START = "com.newnet.android.action.START_DOWNLOAD"
        const val ACTION_CANCEL = "com.newnet.android.action.CANCEL_DOWNLOAD"
        const val EXTRA_DOWNLOAD_ID = "download_id"
        private const val NOTIFICATION_ID = 4100
    }
}
