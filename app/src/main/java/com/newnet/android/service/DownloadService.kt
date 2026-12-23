package com.newnet.android.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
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
import com.newnet.android.core.download.SealDownloadOptions
import com.newnet.android.core.download.TrimRange
import com.newnet.android.data.repository.PersistedSealOptions
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val dao by lazy { (application as NewNetApplication).database.downloadDao() }
    private val notificationManager by lazy { getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var ytdlpInitialized = false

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
                dao.updateProgress(downloadId, "RUNNING", 0f, "Initializing yt-dlp…", entry.title)
                ensureYtDlpInitialized()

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

                dao.updateProgress(downloadId, "RUNNING", 0f, "Starting…", entry.title)
                var lastUpdateMs = 0L

                YoutubeDL.getInstance().execute(
                    request = request,
                    processId = processId(downloadId),
                ) { progress, etaInSeconds, line ->
                    val now = System.currentTimeMillis()
                    if (now - lastUpdateMs >= 300L) {
                        lastUpdateMs = now
                        val fraction = (progress / 100f).coerceIn(0f, 1f)
                        val speedText = if (etaInSeconds > 0L) "ETA ${etaInSeconds}s" else line.take(40)
                        scope.launch {
                            dao.updateProgress(downloadId, "RUNNING", fraction, speedText, entry.title)
                        }
                        notificationManager.notify(
                            NOTIFICATION_ID,
                            buildNotification(entry.title, progress.toInt().coerceIn(0, 100), progress <= 0f, downloadId),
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
                    "${entry.title} ($exportedCount files)"
                } else {
                    mainFile.nameWithoutExtension.ifBlank { entry.title }
                }

                dao.markCompleted(
                    id = downloadId,
                    status = "COMPLETED",
                    title = displayTitle,
                    outputUri = primaryUri?.toString(),
                    filePath = primaryUri?.toString() ?: mainFile.absolutePath,
                )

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
        if (ytdlpInitialized) return
        synchronized(this) {
            if (ytdlpInitialized) return
            YoutubeDL.getInstance().init(applicationContext)
            runCatching { FFmpeg.getInstance().init(applicationContext) }
            ytdlpInitialized = true
        }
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
