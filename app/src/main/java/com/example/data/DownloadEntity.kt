package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.core.MediaDownloadType

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    PROCESSING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean
        get() = this == QUEUED || this == DOWNLOADING || this == PROCESSING || this == SAVING

    val isInProgressTab: Boolean
        get() = isActive || this == PAUSED

    val isFailedTab: Boolean
        get() = this == FAILED || this == CANCELLED
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val workId: String = "",
    val sourceUrl: String,
    val title: String,
    val uploader: String = "",
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = 0L,
    val mediaType: String = MediaDownloadType.VIDEO_MP4.name,
    val qualityLabel: String = "",
    val formatSelector: String = "",
    val status: String = DownloadStatus.QUEUED.name,
    val progressPercent: Int = 0,
    val speedText: String = "",
    val etaSeconds: Long = -1L,
    val fileSizeBytes: Long = 0L,
    val mediaStoreUri: String? = null,
    val fileName: String = "",
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val userAgent: String? = null,
    val referer: String? = null,
    val origin: String? = null,
    val cookie: String? = null,
    val isDirectHttp: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val supportsRange: Boolean = false,
    val downloadSubtitles: Boolean = false,
    val lastPositionMs: Long = 0L,
    val externalSubtitleUrl: String? = null,
    val externalAudioUrl: String? = null
) {
    fun downloadStatus(): DownloadStatus =
        runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.FAILED)

    fun downloadMediaType(): MediaDownloadType =
        runCatching { MediaDownloadType.valueOf(mediaType) }.getOrDefault(MediaDownloadType.VIDEO_MP4)
}
