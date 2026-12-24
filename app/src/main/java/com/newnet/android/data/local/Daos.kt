package com.newnet.android.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScrobbleDao {
    @Query("SELECT * FROM recent_scrobbles ORDER BY timestampEpochMs DESC LIMIT 50")
    fun observeRecent(): Flow<List<ScrobbleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecent(entry: ScrobbleEntity): Long

    @Query("SELECT COUNT(*) FROM recent_scrobbles WHERE trackKey = :trackKey AND timestampEpochMs >= :sinceMs")
    suspend fun countRecentForKey(trackKey: String, sinceMs: Long): Int

    @Query("DELETE FROM recent_scrobbles")
    suspend fun clearRecent()

    @Query("SELECT * FROM pending_scrobbles ORDER BY createdAtEpochMs ASC")
    suspend fun getAllPending(): List<PendingScrobbleEntity>

    @Query("SELECT COUNT(*) FROM pending_scrobbles")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPending(entry: PendingScrobbleEntity): Long

    @Query("DELETE FROM pending_scrobbles WHERE id = :id")
    suspend fun deletePending(id: Long)

    @Query("UPDATE pending_scrobbles SET attemptCount = :attemptCount, lastAttemptEpochMs = :lastAttemptMs WHERE id = :id")
    suspend fun updatePendingAttempt(id: Long, attemptCount: Int, lastAttemptMs: Long)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAtEpochMs DESC LIMIT 50")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: DownloadEntity): Long

    @Query("UPDATE downloads SET status = :status, progress = :progress, speedText = :speedText WHERE id = :id")
    suspend fun updateProgress(id: Long, status: String, progress: Float, speedText: String)

    @Query("UPDATE downloads SET title = :title, thumbnailUrl = COALESCE(:thumbnailUrl, thumbnailUrl) WHERE id = :id")
    suspend fun updateMetadata(id: Long, title: String, thumbnailUrl: String?)

    @Query("UPDATE downloads SET status = :status, progress = 1.0, speedText = '', title = :title, thumbnailUrl = COALESCE(:thumbnailUrl, thumbnailUrl), outputUri = :outputUri, filePath = :filePath, errorMessage = NULL WHERE id = :id")
    suspend fun markCompleted(id: Long, status: String, title: String, thumbnailUrl: String?, outputUri: String?, filePath: String?)

    @Query("UPDATE downloads SET status = :status, speedText = '', errorMessage = :errorMessage WHERE id = :id")
    suspend fun markFailed(id: Long, status: String, errorMessage: String?)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()
}

@Dao
interface CommandTemplateDao {
    @Query("SELECT * FROM command_templates ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<CommandTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(template: CommandTemplateEntity): Long

    @Query("DELETE FROM command_templates WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TorrentDao {
    @Query("SELECT * FROM torrents ORDER BY createdAtEpochMs DESC LIMIT 100")
    fun observeAll(): Flow<List<TorrentEntity>>

    @Query("SELECT * FROM torrents WHERE infoHash = :infoHash LIMIT 1")
    suspend fun getByHash(infoHash: String): TorrentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: TorrentEntity)

    @Query(
        """
        UPDATE torrents
        SET name = :name,
            status = :status,
            progress = :progress,
            totalBytes = :totalBytes,
            downloadedBytes = :downloadedBytes,
            downloadRateBps = :downloadRateBps,
            uploadRateBps = :uploadRateBps,
            numPeers = :numPeers,
            numSeeds = :numSeeds,
            errorMessage = :errorMessage
        WHERE infoHash = :infoHash
        """,
    )
    suspend fun updateStats(
        infoHash: String,
        name: String,
        status: String,
        progress: Float,
        totalBytes: Long,
        downloadedBytes: Long,
        downloadRateBps: Long,
        uploadRateBps: Long,
        numPeers: Int,
        numSeeds: Int,
        errorMessage: String?,
    )

    @Query("UPDATE torrents SET status = :status, downloadRateBps = 0, uploadRateBps = 0 WHERE infoHash = :infoHash")
    suspend fun updateStatus(infoHash: String, status: String)

    @Query("UPDATE torrents SET sequential = :sequential WHERE infoHash = :infoHash")
    suspend fun updateSequential(infoHash: String, sequential: Boolean)

    @Query("UPDATE torrents SET autoStopSeeding = :autoStop WHERE infoHash = :infoHash")
    suspend fun updateAutoStop(infoHash: String, autoStop: Boolean)

    @Query("UPDATE torrents SET status = :status, progress = 1.0, downloadRateBps = 0, uploadRateBps = :uploadRateBps, outputUri = :outputUri, errorMessage = NULL WHERE infoHash = :infoHash")
    suspend fun markCompleted(infoHash: String, status: String, uploadRateBps: Long, outputUri: String?)

    @Query("UPDATE torrents SET status = 'ERROR', downloadRateBps = 0, uploadRateBps = 0, errorMessage = :errorMessage WHERE infoHash = :infoHash")
    suspend fun markError(infoHash: String, errorMessage: String?)

    @Query("DELETE FROM torrents WHERE infoHash = :infoHash")
    suspend fun deleteByHash(infoHash: String)

    @Query("DELETE FROM torrents WHERE status IN ('COMPLETED', 'ERROR')")
    suspend fun clearFinished()
}
