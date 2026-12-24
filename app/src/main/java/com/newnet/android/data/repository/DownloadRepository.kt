package com.newnet.android.data.repository

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.newnet.android.core.download.DownloadFormat
import com.newnet.android.core.download.DownloadStatusFormatter
import com.newnet.android.core.download.MediaInfoParser
import com.newnet.android.core.download.MediaInfoSummary
import com.newnet.android.core.download.SealDownloadOptions
import com.newnet.android.core.download.TrimRange
import com.newnet.android.core.download.UrlValidator
import com.newnet.android.core.network.FriendlyNetworkError
import com.newnet.android.data.local.CommandTemplateEntity
import com.newnet.android.data.local.DownloadEntity
import com.newnet.android.data.local.NewNetDatabase
import com.newnet.android.service.DownloadService
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PersistedSealOptions(
    val resolution: String = "FHD_1080",
    val codecPreset: String = "COMPATIBILITY",
    val mergeToMkv: Boolean = false,
    val audioQuality: String = "HIGH",
    val formatIdOverride: String = "",
    val embedMetadata: Boolean = true,
    val embedThumbnail: Boolean = true,
    val embedChapters: Boolean = true,
    val splitByChapters: Boolean = false,
    val saveThumbnailFile: Boolean = false,
    val downloadSubtitles: Boolean = false,
    val embedSubtitles: Boolean = true,
    val includeAutoSubtitles: Boolean = false,
    val subtitleLanguage: String = "en",
    val subtitleFormat: String = "SRT",
    val sponsorBlockEnabled: Boolean = false,
    val sponsorBlockCategories: String = SealDownloadOptions.DEFAULT_SPONSORBLOCK_CATEGORIES,
    val downloadPlaylist: Boolean = false,
    val restrictFilenames: Boolean = false,
    val useDownloadArchive: Boolean = false,
    val concurrentFragments: Int = 4,
    val forceIpv4: Boolean = false,
    val rateLimitKbps: Int? = null,
    val customArgs: String = "",
) {
    fun toDomain(): SealDownloadOptions = SealDownloadOptions(
        resolution = runCatching { com.newnet.android.core.download.VideoResolution.valueOf(resolution) }
            .getOrDefault(com.newnet.android.core.download.VideoResolution.FHD_1080),
        videoCodecPreset = runCatching { com.newnet.android.core.download.VideoCodecPreset.valueOf(codecPreset) }
            .getOrDefault(com.newnet.android.core.download.VideoCodecPreset.COMPATIBILITY),
        mergeToMkv = mergeToMkv,
        audioQuality = runCatching { com.newnet.android.core.download.AudioQualityPreset.valueOf(audioQuality) }
            .getOrDefault(com.newnet.android.core.download.AudioQualityPreset.HIGH),
        formatIdOverride = formatIdOverride,
        embedMetadata = embedMetadata,
        embedThumbnail = embedThumbnail,
        embedChapters = embedChapters,
        splitByChapters = splitByChapters,
        saveThumbnailFile = saveThumbnailFile,
        downloadSubtitles = downloadSubtitles,
        embedSubtitles = embedSubtitles,
        includeAutoSubtitles = includeAutoSubtitles,
        subtitleLanguage = subtitleLanguage,
        subtitleFormat = runCatching { com.newnet.android.core.download.SubtitleFormat.valueOf(subtitleFormat) }
            .getOrDefault(com.newnet.android.core.download.SubtitleFormat.SRT),
        sponsorBlockEnabled = sponsorBlockEnabled,
        sponsorBlockCategories = sponsorBlockCategories,
        downloadPlaylist = downloadPlaylist,
        restrictFilenames = restrictFilenames,
        useDownloadArchive = useDownloadArchive,
        concurrentFragments = concurrentFragments,
        forceIpv4 = forceIpv4,
        rateLimitKbps = rateLimitKbps,
        customArgs = customArgs,
    )

    companion object {
        fun fromDomain(o: SealDownloadOptions) = PersistedSealOptions(
            resolution = o.resolution.name,
            codecPreset = o.videoCodecPreset.name,
            mergeToMkv = o.mergeToMkv,
            audioQuality = o.audioQuality.name,
            formatIdOverride = o.formatIdOverride,
            embedMetadata = o.embedMetadata,
            embedThumbnail = o.embedThumbnail,
            embedChapters = o.embedChapters,
            splitByChapters = o.splitByChapters,
            saveThumbnailFile = o.saveThumbnailFile,
            downloadSubtitles = o.downloadSubtitles,
            embedSubtitles = o.embedSubtitles,
            includeAutoSubtitles = o.includeAutoSubtitles,
            subtitleLanguage = o.subtitleLanguage,
            subtitleFormat = o.subtitleFormat.name,
            sponsorBlockEnabled = o.sponsorBlockEnabled,
            sponsorBlockCategories = o.sponsorBlockCategories,
            downloadPlaylist = o.downloadPlaylist,
            restrictFilenames = o.restrictFilenames,
            useDownloadArchive = o.useDownloadArchive,
            concurrentFragments = o.concurrentFragments,
            forceIpv4 = o.forceIpv4,
            rateLimitKbps = o.rateLimitKbps,
            customArgs = o.customArgs,
        )
    }
}

class DownloadRepository(
    private val context: Context,
    database: NewNetDatabase,
) {
    private val downloadDao = database.downloadDao()
    private val templateDao = database.commandTemplateDao()
    private val json = Json { ignoreUnknownKeys = true }

    val downloads: Flow<List<DownloadEntity>> = downloadDao.observeAll()
    val templates: Flow<List<CommandTemplateEntity>> = templateDao.observeAll()

    fun isYtDlpInstalled(): Boolean = YtDlpInitializer.isInstalled(context)

    suspend fun installYtDlp(onProgress: (Float) -> Unit = {}): Result<String> =
        YtDlpInitializer.downloadAndInstall(context, onProgress)

    suspend fun fetchMediaInfo(url: String): Result<MediaInfoSummary> = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!UrlValidator.isValidHttpsUrl(cleanUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid HTTPS URL"))
        }
        runCatching {
            YtDlpInitializer.ensureReady(context)
            val request = YoutubeDLRequest(cleanUrl).apply {
                addOption("--flat-playlist")
                addOption("--dump-single-json")
                addOption("-R", "1")
                addOption("--socket-timeout", "10")
            }
            val response = YoutubeDL.getInstance().execute(request, "newnet_info_${cleanUrl.hashCode()}")
            MediaInfoParser.parse(response.out) ?: error("Unable to read media info")
        }
    }

    suspend fun enqueueDownload(
        url: String,
        format: DownloadFormat,
        trimRange: TrimRange,
        options: SealDownloadOptions = SealDownloadOptions(),
        titleOverride: String? = null,
        thumbnailUrl: String? = null,
    ): Result<Long> {
        val cleanUrl = url.trim()
        if (!UrlValidator.isValidHttpsUrl(cleanUrl)) {
            return Result.failure(IllegalArgumentException("Enter a valid HTTPS URL"))
        }
        if (!trimRange.isValid()) {
            return Result.failure(IllegalArgumentException("Invalid trim range"))
        }
        val optionsJson = json.encodeToString(PersistedSealOptions.fromDomain(options))
        val cleanThumb = thumbnailUrl?.takeIf { UrlValidator.isValidHttpsUrl(it) }
            ?: DownloadStatusFormatter.instantThumbnailUrl(cleanUrl)
        val id = downloadDao.insert(
            DownloadEntity(
                url = cleanUrl,
                title = titleOverride?.takeIf { it.isNotBlank() } ?: Uri.parse(cleanUrl).host ?: cleanUrl,
                format = format.name,
                status = "QUEUED",
                trimStartSec = trimRange.startSeconds,
                trimEndSec = trimRange.endSeconds,
                thumbnailUrl = cleanThumb,
                optionsJson = optionsJson,
            ),
        )
        val intent = Intent(context, DownloadService::class.java).apply {
            action = DownloadService.ACTION_START
            putExtra(DownloadService.EXTRA_DOWNLOAD_ID, id)
        }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { err ->
            downloadDao.markFailed(id, "FAILED", err.message ?: "Unable to start download service")
            return Result.failure(err)
        }
        return Result.success(id)
    }

    fun cancelDownload(downloadId: Long) {
        val intent = Intent(context, DownloadService::class.java).apply {
            action = DownloadService.ACTION_CANCEL
            putExtra(DownloadService.EXTRA_DOWNLOAD_ID, downloadId)
        }
        context.startService(intent)
    }

    suspend fun retryDownload(downloadId: Long) {
        val existing = downloadDao.getById(downloadId) ?: return
        downloadDao.updateProgress(existing.id, "QUEUED", 0f, "")
        val intent = Intent(context, DownloadService::class.java).apply {
            action = DownloadService.ACTION_START
            putExtra(DownloadService.EXTRA_DOWNLOAD_ID, existing.id)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    suspend fun deleteDownload(downloadId: Long) {
        downloadDao.deleteById(downloadId)
        runCatching {
            java.io.File(context.filesDir, "thumbnails/dl_$downloadId.jpg").delete()
        }
    }

    suspend fun clearFinished() {
        downloadDao.clearFinished()
    }

    suspend fun saveTemplate(name: String, args: String) {
        if (name.isBlank() || args.isBlank()) return
        templateDao.insert(CommandTemplateEntity(name = name.trim(), args = args.trim()))
    }

    suspend fun deleteTemplate(id: Long) {
        templateDao.deleteById(id)
    }

    fun setAsRingtone(uriString: String): Boolean {
        return if (Settings.System.canWrite(context)) {
            runCatching {
                RingtoneManager.setActualDefaultRingtoneUri(
                    context,
                    RingtoneManager.TYPE_RINGTONE,
                    Uri.parse(uriString),
                )
            }.isSuccess
        } else {
            false
        }
    }

    suspend fun updateYtDlp(channel: String = "stable"): Result<String> = withContext(Dispatchers.IO) {
        if (!UrlValidator.isTrustedUpdateChannel(channel)) {
            return@withContext Result.failure(IllegalArgumentException("Untrusted update channel"))
        }
        if (!YtDlpInitializer.isInstalled(context)) {
            return@withContext YtDlpInitializer.downloadAndInstall(context)
        }
        runCatching {
            YtDlpInitializer.ensureReady(context)
            val updateChannel = if (channel == "nightly") {
                YoutubeDL.UpdateChannel.NIGHTLY
            } else {
                YoutubeDL.UpdateChannel.STABLE
            }
            val status = YoutubeDL.getInstance().updateYoutubeDL(context, updateChannel)
            val ver = YoutubeDL.getInstance().version(context).orEmpty()
            "${status?.name ?: "OK"}${if (ver.isNotBlank()) " · $ver" else ""}"
        }.recoverCatching { err ->
            throw java.io.IOException(FriendlyNetworkError.from(err), err)
        }
    }
}
