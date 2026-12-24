package com.newnet.android.data.repository

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.newnet.android.core.torrent.TorrentUtils
import com.newnet.android.data.local.NewNetDatabase
import com.newnet.android.data.local.TorrentEntity
import com.newnet.android.service.TorrentService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.libtorrent4j.TorrentInfo
import java.io.File
import java.util.Locale

class TorrentRepository(
    private val context: Context,
    database: NewNetDatabase,
) {
    private val dao = database.torrentDao()

    val torrents: Flow<List<TorrentEntity>> = dao.observeAll()

    fun rootTorrentsDir(): File =
        File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "torrents").apply {
            mkdirs()
        }

    fun torrentFilesDir(context: Context = this.context): File =
        File(context.filesDir, "torrent_sources").apply { mkdirs() }

    suspend fun addMagnet(
        rawMagnet: String,
        sequential: Boolean,
        autoStopSeeding: Boolean,
    ): Result<String> = withContext(Dispatchers.IO) {
        val magnet = TorrentUtils.extractFirstMagnetUri(rawMagnet) ?: rawMagnet.trim()
        if (!TorrentUtils.isMagnetUri(magnet)) {
            return@withContext Result.failure(IllegalArgumentException("Enter a valid magnet link"))
        }
        val infoHash = TorrentUtils.extractMagnetHash(magnet)
            ?: return@withContext Result.failure(IllegalArgumentException("Missing info hash in magnet link"))
        val name = TorrentUtils.extractMagnetDisplayName(magnet) ?: "Torrent ${infoHash.take(8)}"
        val saveDir = File(rootTorrentsDir(), infoHash).apply { mkdirs() }

        dao.upsert(
            TorrentEntity(
                infoHash = infoHash,
                name = name,
                sourceUri = magnet,
                saveDir = saveDir.absolutePath,
                status = "METADATA",
                sequential = sequential,
                autoStopSeeding = autoStopSeeding,
            ),
        )
        startServiceAction(TorrentService.ACTION_ADD, infoHash)
        Result.success(infoHash)
    }

    suspend fun addTorrentFile(
        uri: Uri,
        sequential: Boolean,
        autoStopSeeding: Boolean,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to read .torrent file")
            if (bytes.isEmpty() || bytes.size > 15 * 1024 * 1024) {
                error("Invalid .torrent file size")
            }
            val info = TorrentInfo.bdecode(bytes)
            if (!info.isValid) error("Invalid .torrent file")
            val infoHash = info.infoHash().toHex().lowercase(Locale.US)
            val name = info.name().ifBlank { "Torrent ${infoHash.take(8)}" }
            val sourceFile = File(torrentFilesDir(), "$infoHash.torrent")
            sourceFile.writeBytes(bytes)
            val saveDir = File(rootTorrentsDir(), infoHash).apply { mkdirs() }

            dao.upsert(
                TorrentEntity(
                    infoHash = infoHash,
                    name = name,
                    sourceUri = sourceFile.absolutePath,
                    saveDir = saveDir.absolutePath,
                    status = "QUEUED",
                    totalBytes = info.totalSize(),
                    sequential = sequential,
                    autoStopSeeding = autoStopSeeding,
                ),
            )
            startServiceAction(TorrentService.ACTION_ADD, infoHash)
            infoHash
        }
    }

    suspend fun togglePause(infoHash: String) {
        val current = dao.getByHash(infoHash) ?: return
        val action = if (current.status == "PAUSED" || current.status == "ERROR") {
            TorrentService.ACTION_RESUME
        } else {
            TorrentService.ACTION_PAUSE
        }
        startServiceAction(action, infoHash)
    }

    suspend fun setSequential(infoHash: String, sequential: Boolean) {
        dao.updateSequential(infoHash, sequential)
        startServiceAction(TorrentService.ACTION_SET_SEQUENTIAL, infoHash) {
            putExtra(TorrentService.EXTRA_BOOL, sequential)
        }
    }

    suspend fun setAutoStopSeeding(infoHash: String, autoStop: Boolean) {
        dao.updateAutoStop(infoHash, autoStop)
    }

    suspend fun removeTorrent(infoHash: String, deleteFiles: Boolean) = withContext(Dispatchers.IO) {
        if (!isSafeInfoHash(infoHash)) return@withContext
        startServiceAction(TorrentService.ACTION_REMOVE, infoHash) {
            putExtra(TorrentService.EXTRA_BOOL, deleteFiles)
        }
        val existing = dao.getByHash(infoHash)
        dao.deleteByHash(infoHash)
        runCatching {
            val source = File(torrentFilesDir(), "$infoHash.torrent")
            if (isInside(source, torrentFilesDir())) source.delete()
        }
        if (deleteFiles && existing != null) {
            runCatching {
                val targetDir = File(existing.saveDir)
                if (isInside(targetDir, rootTorrentsDir())) {
                    targetDir.deleteRecursively()
                }
            }
        }
    }

    private fun isSafeInfoHash(raw: String): Boolean =
        Regex("""^[0-9a-f]{40}$""").matches(raw.lowercase(Locale.US))

    private fun isInside(child: File, parent: File): Boolean = runCatching {
        val parentPath = parent.canonicalPath + File.separator
        child.canonicalPath.startsWith(parentPath)
    }.getOrDefault(false)

    suspend fun clearFinished() {
        dao.clearFinished()
    }

    /**
     * Returns the largest downloaded file as a shareable FileProvider URI so tapping a
     * completed torrent opens it in Android's default player or system chooser.
     */
    fun getPrimaryOpenUri(entity: TorrentEntity): Pair<Uri, String>? {
        val dir = File(entity.saveDir)
        if (!dir.exists() || !isInside(dir, rootTorrentsDir())) return null
        val largestFile = dir.walkTopDown()
            .filter { it.isFile && it.length() > 0L && !it.name.endsWith(".parts") }
            .maxByOrNull { it.length() }
            ?: return null
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", largestFile)
        }.getOrNull() ?: return null
        val mime = guessMimeType(largestFile.extension)
        return uri to mime
    }

    /**
     * Copies completed torrent files into public `Downloads/NewNet/` via MediaStore.
     */
    suspend fun exportToDownloads(entity: TorrentEntity): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(entity.saveDir)
            if (!dir.exists() || !isInside(dir, rootTorrentsDir())) error("Files not found")
            val files = dir.walkTopDown()
                .filter { it.isFile && it.length() > 0L && !it.name.endsWith(".parts") }
                .toList()
            if (files.isEmpty()) error("No downloaded files found")

            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            var exported = 0
            for (file in files) {
                val safeName = file.name.replace(Regex("""[/\\:*?"<>|]"""), "_").take(180)
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                    put(MediaStore.MediaColumns.MIME_TYPE, guessMimeType(file.extension))
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NewNet")
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                }
                val uri = context.contentResolver.insert(collection, values) ?: continue
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        file.inputStream().use { input -> input.copyTo(out) }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        context.contentResolver.update(
                            uri,
                            ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                            null,
                            null,
                        )
                    }
                    exported++
                }.onFailure {
                    context.contentResolver.delete(uri, null, null)
                }
            }
            if (exported == 0) error("Failed to export files")
            exported
        }
    }

    private fun guessMimeType(ext: String): String = when (ext.lowercase(Locale.US)) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "avi" -> "video/x-msvideo"
        "mp3" -> "audio/mpeg"
        "m4a", "aac" -> "audio/mp4"
        "flac" -> "audio/flac"
        "opus", "ogg" -> "audio/ogg"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        else -> "*/*"
    }

    private fun startServiceAction(
        action: String,
        infoHash: String,
        extras: (Intent.() -> Unit)? = null,
    ) {
        val intent = Intent(context, TorrentService::class.java).apply {
            this.action = action
            putExtra(TorrentService.EXTRA_INFO_HASH, infoHash)
            extras?.invoke(this)
        }
        runCatching {
            if (action == TorrentService.ACTION_ADD || action == TorrentService.ACTION_RESUME) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
