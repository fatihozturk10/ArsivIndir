package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query(
        "SELECT * FROM downloads WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED', 'PROCESSING', 'SAVING') " +
            "ORDER BY createdAt DESC"
    )
    fun observeActive(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: DownloadEntity): Long

    @Query("UPDATE downloads SET workId = :workId WHERE id = :id")
    suspend fun updateWorkId(id: Long, workId: String)

    @Query(
        "UPDATE downloads SET status = :status, progressPercent = :progress, " +
            "speedText = :speedText, etaSeconds = :etaSeconds, errorMessage = NULL " +
            "WHERE id = :id AND status NOT IN ('PAUSED', 'CANCELLED')"
    )
    suspend fun updateProgress(
        id: Long,
        status: String,
        progress: Int,
        speedText: String,
        etaSeconds: Long
    )

    @Query(
        "UPDATE downloads SET status = :status, progressPercent = :progress, " +
            "speedText = :speedText, etaSeconds = :etaSeconds, downloadedBytes = :downloadedBytes, " +
            "totalBytes = :totalBytes, supportsRange = :supportsRange, errorMessage = NULL " +
            "WHERE id = :id AND status NOT IN ('PAUSED', 'CANCELLED')"
    )
    suspend fun updateByteProgress(
        id: Long,
        status: String,
        progress: Int,
        speedText: String,
        etaSeconds: Long,
        downloadedBytes: Long,
        totalBytes: Long,
        supportsRange: Boolean
    )

    @Query(
        "UPDATE downloads SET status = 'PAUSED', progressPercent = :progress, speedText = '', " +
            "etaSeconds = -1, downloadedBytes = :downloadedBytes, totalBytes = :totalBytes, " +
            "errorMessage = :message WHERE id = :id"
    )
    suspend fun markPaused(
        id: Long,
        downloadedBytes: Long,
        totalBytes: Long,
        progress: Int,
        message: String?
    )

    @Query(
        "UPDATE downloads SET status = 'COMPLETED', progressPercent = 100, speedText = '', " +
            "etaSeconds = 0, fileSizeBytes = :fileSizeBytes, downloadedBytes = :fileSizeBytes, " +
            "totalBytes = :fileSizeBytes, mediaStoreUri = :uri, " +
            "fileName = :fileName, errorMessage = NULL WHERE id = :id"
    )
    suspend fun markCompleted(
        id: Long,
        fileSizeBytes: Long,
        uri: String,
        fileName: String
    )

    @Query(
        "UPDATE downloads SET status = 'FAILED', speedText = '', etaSeconds = -1, " +
            "errorMessage = :errorMessage WHERE id = :id"
    )
    suspend fun markFailed(id: Long, errorMessage: String)

    @Query(
        "UPDATE downloads SET status = 'CANCELLED', speedText = '', etaSeconds = -1, " +
            "errorMessage = :message WHERE id = :id"
    )
    suspend fun markCancelled(id: Long, message: String?)

    @Query(
        "UPDATE downloads SET status = 'CANCELLED', speedText = '', etaSeconds = -1, " +
            "errorMessage = :message WHERE id = :id AND status != 'PAUSED'"
    )
    suspend fun markCancelledIfNotPaused(id: Long, message: String?)

    @Query(
        "UPDATE downloads SET status = 'QUEUED', workId = :workId, speedText = '', " +
            "etaSeconds = -1, errorMessage = NULL WHERE id = :id"
    )
    suspend fun prepareResume(id: Long, workId: String)

    @Query(
        "UPDATE downloads SET status = 'QUEUED', workId = :workId, progressPercent = 0, " +
            "downloadedBytes = 0, speedText = '', etaSeconds = -1, errorMessage = NULL, " +
            "createdAt = :timestamp WHERE id = :id"
    )
    suspend fun prepareRetry(id: Long, workId: String, timestamp: Long)

    @Query("UPDATE downloads SET lastPositionMs = :positionMs WHERE id = :id")
    suspend fun updatePlaybackPosition(id: Long, positionMs: Long)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: Long)
}
