package com.newnet.android.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recent_scrobbles")
data class ScrobbleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String?,
    val timestampEpochMs: Long,
    val trackKey: String,
)

@Entity(tableName = "pending_scrobbles")
data class PendingScrobbleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val provider: String, // "LAST_FM" or "LISTEN_BRAINZ"
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val startedAtEpochSec: Long,
    val attemptCount: Int = 0,
    val lastAttemptEpochMs: Long = 0L,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val format: String, // VIDEO, AUDIO_MP3, AUDIO_M4A, AUDIO_OPUS, GIF, RINGTONE
    val status: String, // QUEUED, RUNNING, COMPLETED, FAILED, CANCELLED
    val progress: Float = 0f,
    val speedText: String = "",
    val outputUri: String? = null,
    val filePath: String? = null,
    val errorMessage: String? = null,
    val trimStartSec: Int = 0,
    val trimEndSec: Int? = null,
    val thumbnailUrl: String? = null,
    val optionsJson: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "command_templates")
data class CommandTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val args: String,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "torrents")
data class TorrentEntity(
    @PrimaryKey val infoHash: String,
    val name: String,
    val sourceUri: String,
    val saveDir: String,
    val status: String, // METADATA, QUEUED, CHECKING, DOWNLOADING, SEEDING, PAUSED, COMPLETED, ERROR
    val progress: Float = 0f,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val downloadRateBps: Long = 0L,
    val uploadRateBps: Long = 0L,
    val numPeers: Int = 0,
    val numSeeds: Int = 0,
    val sequential: Boolean = false,
    val autoStopSeeding: Boolean = true,
    val outputUri: String? = null,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
)
