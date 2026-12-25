package com.example.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.browser.BrowserDownloadSelection
import com.example.browser.CapturedMediaItem
import com.example.browser.HlsQualityVariant
import com.example.browser.MediaContentTag
import com.example.browser.UnifiedLinkResolver
import com.example.core.DownloadErrorMapper
import com.example.core.DownloadErrorType
import com.example.core.MediaDownloadType
import com.example.core.MediaInfo
import com.example.core.SystemChecks
import com.example.core.VideoQualityOption
import com.example.worker.DownloadWorker
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

class DownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val unifiedLinkResolver: UnifiedLinkResolver
) {

    private val workManager: WorkManager by lazy { WorkManager.getInstance(context) }

    val allDownloads: Flow<List<DownloadEntity>> = downloadDao.observeAll()
    val activeDownloads: Flow<List<DownloadEntity>> = downloadDao.observeActive()

    suspend fun analyzeUrl(rawUrl: String): Result<MediaInfo> = unifiedLinkResolver.resolve(rawUrl)

    suspend fun enqueueDownload(
        mediaInfo: MediaInfo,
        mediaType: MediaDownloadType,
        selectedQuality: VideoQualityOption?,
        customTitle: String? = null,
        downloadSubtitles: Boolean = false
    ): Result<Long> {
        val estimatedBytes = if (mediaType.isAudio) {
            mediaInfo.estimatedAudioBytes
        } else {
            selectedQuality?.estimatedSizeBytes ?: 0L
        }
        val preflightError = checkDeviceReadiness(estimatedBytes)
        if (preflightError != null) return Result.failure(preflightError)

        val qualityLabel = when (mediaType) {
            MediaDownloadType.VIDEO_MP4 -> selectedQuality?.label ?: "En İyi MP4"
            MediaDownloadType.AUDIO_M4A -> "M4A • Orijinal"
            MediaDownloadType.AUDIO_MP3 -> "MP3 • 192 kbps"
        }

        val formatSelector = if (mediaType == MediaDownloadType.VIDEO_MP4) {
            selectedQuality?.formatSelector.orEmpty()
        } else {
            ""
        }

        val targetUrl = if (!mediaType.isAudio && !selectedQuality?.directStreamUrl.isNullOrBlank()) {
            selectedQuality!!.directStreamUrl!!
        } else {
            mediaInfo.sourceUrl
        }

        val effectiveTitle = customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: mediaInfo.title
        val useDirectHttp = mediaInfo.isDirectHttp && !mediaType.isAudio && !downloadSubtitles

        val entity = DownloadEntity(
            sourceUrl = targetUrl,
            title = effectiveTitle,
            uploader = mediaInfo.uploader,
            thumbnailUrl = mediaInfo.thumbnailUrl,
            durationSeconds = mediaInfo.durationSeconds,
            mediaType = mediaType.name,
            qualityLabel = qualityLabel,
            formatSelector = formatSelector,
            status = DownloadStatus.QUEUED.name,
            userAgent = mediaInfo.httpHeaders.userAgent,
            referer = mediaInfo.httpHeaders.referer,
            origin = mediaInfo.httpHeaders.origin,
            cookie = mediaInfo.httpHeaders.cookie,
            isDirectHttp = useDirectHttp,
            totalBytes = estimatedBytes.coerceAtLeast(0L),
            downloadSubtitles = downloadSubtitles && !mediaType.isAudio
        )

        val downloadId = downloadDao.insert(entity)
        val workId = scheduleWorker(downloadId)
        downloadDao.updateWorkId(downloadId, workId)
        return Result.success(downloadId)
    }

    suspend fun enqueueCapturedMedia(
        item: CapturedMediaItem,
        selectedVariant: HlsQualityVariant?,
        selection: BrowserDownloadSelection = BrowserDownloadSelection()
    ): Result<Long> {
        if (item.isDrmOrBlocked) {
            return Result.failure(
                IllegalStateException(
                    item.drmReason ?: DownloadErrorMapper.userMessage(context, DownloadErrorType.DrmOrProtected)
                )
            )
        }
        val expectedBytes = selectedVariant?.estimatedSizeBytes?.takeIf { it > 0L }
            ?: item.contentLengthBytes.coerceAtLeast(0L)
        val preflightError = checkDeviceReadiness(if (selection.audioOnly) 0L else expectedBytes)
        if (preflightError != null) return Result.failure(preflightError)

        val chosenAudio = selection.selectedAudioTrackId?.let { id ->
            item.audioTracks.firstOrNull { it.id == id }
        } ?: item.audioTracks.firstOrNull { it.isDefault } ?: item.audioTracks.firstOrNull()

        val effectiveTag = when {
            selection.contentTag != MediaContentTag.AUTO -> selection.contentTag
            item.detectedTag != MediaContentTag.AUTO -> item.detectedTag
            else -> MediaContentTag.AUTO
        }

        val baseTitle = selection.customTitle?.trim()?.takeIf { it.isNotEmpty() } ?: item.title
        val finalTitle = if (effectiveTag.fileSuffix.isNotBlank() &&
            !baseTitle.contains(effectiveTag.fileSuffix, ignoreCase = true)
        ) {
            "$baseTitle (${effectiveTag.fileSuffix})"
        } else {
            baseTitle
        }

        val mediaType = if (selection.audioOnly) {
            MediaDownloadType.AUDIO_M4A
        } else {
            MediaDownloadType.VIDEO_MP4
        }

        // If user selected a specific audio/dubbing track on a multi-audio HLS/DASH master,
        // download from the master URL with an explicit height + language format selector so yt-dlp+FFmpeg muxes both!
        val hasMultiAudioMaster = !item.format.isDirectFile && item.audioTracks.isNotEmpty()
        val targetUrl = when {
            selection.audioOnly && !chosenAudio?.streamUrl.isNullOrBlank() -> chosenAudio!!.streamUrl!!
            hasMultiAudioMaster -> item.url
            selectedVariant != null -> selectedVariant.streamUrl
            else -> item.url
        }

        val formatSelector = buildBrowserFormatSelector(
            item = item,
            selectedVariant = selectedVariant,
            fallbackMaxHeight = selection.fallbackMaxHeight,
            chosenAudioLang = chosenAudio?.language,
            audioOnly = selection.audioOnly,
            hasMultiAudioMaster = hasMultiAudioMaster
        )

        val qualityLabel = buildString {
            if (selection.audioOnly) {
                append("M4A • Ses")
            } else {
                append(item.format.badge)
                val res = selectedVariant?.label
                    ?: selection.fallbackMaxHeight?.let { "${it}p" }
                    ?: item.resolutionLabel
                if (!res.isNullOrBlank()) {
                    append(" • ")
                    append(res)
                }
            }
            if (chosenAudio != null && item.audioTracks.size > 1) {
                append(" • ")
                append(chosenAudio.label)
            } else if (effectiveTag != MediaContentTag.AUTO) {
                append(" • ")
                append(effectiveTag.displayLabel)
            }
            if (selection.selectedSubtitleTrack != null || selection.autoSubtitles) {
                append(" • Altyazı")
            }
        }

        val useDirectHttp = item.format.isDirectFile && !selection.audioOnly

        val entity = DownloadEntity(
            sourceUrl = targetUrl,
            title = finalTitle,
            uploader = item.sourceHost.ifBlank { "Tarayıcı (${item.format.badge})" },
            thumbnailUrl = item.posterUrl,
            durationSeconds = selectedVariant?.durationSeconds?.takeIf { it > 0L } ?: item.durationSeconds,
            mediaType = mediaType.name,
            qualityLabel = qualityLabel,
            formatSelector = formatSelector,
            status = DownloadStatus.QUEUED.name,
            userAgent = item.headers.userAgent,
            referer = item.headers.referer,
            origin = item.headers.origin,
            cookie = item.headers.cookie,
            isDirectHttp = useDirectHttp,
            totalBytes = if (selection.audioOnly) 0L else expectedBytes,
            downloadSubtitles = (selection.autoSubtitles || selection.selectedSubtitleTrack != null) && !selection.audioOnly,
            externalSubtitleUrl = selection.selectedSubtitleTrack?.url,
            externalAudioUrl = chosenAudio?.streamUrl
        )

        val downloadId = downloadDao.insert(entity)
        val workId = scheduleWorker(downloadId)
        downloadDao.updateWorkId(downloadId, workId)
        return Result.success(downloadId)
    }

    private fun buildBrowserFormatSelector(
        item: CapturedMediaItem,
        selectedVariant: HlsQualityVariant?,
        fallbackMaxHeight: Int?,
        chosenAudioLang: String?,
        audioOnly: Boolean,
        hasMultiAudioMaster: Boolean
    ): String {
        if (audioOnly) {
            return if (!chosenAudioLang.isNullOrBlank()) {
                "bestaudio[language^=$chosenAudioLang]/bestaudio/best"
            } else {
                "bestaudio/best"
            }
        }
        if (item.format.isDirectFile) return ""

        val targetHeight = selectedVariant?.height?.takeIf { it > 0 } ?: fallbackMaxHeight
        val lang = chosenAudioLang?.trim()?.takeIf { it.isNotBlank() }

        return when {
            hasMultiAudioMaster && targetHeight != null && lang != null ->
                "bestvideo[height<=$targetHeight]+bestaudio[language^=$lang]/bestvideo[height<=$targetHeight]+bestaudio/best[height<=$targetHeight]/best"
            hasMultiAudioMaster && lang != null ->
                "bestvideo+bestaudio[language^=$lang]/bestvideo+bestaudio/best"
            targetHeight != null ->
                "bestvideo[height<=$targetHeight]+bestaudio/best[height<=$targetHeight]/best"
            else -> "bestvideo+bestaudio/best"
        }
    }

    suspend fun pauseDownload(item: DownloadEntity) {
        // Mark PAUSED first so DownloadWorker preserves partial files when cancelled
        downloadDao.markPaused(
            id = item.id,
            downloadedBytes = item.downloadedBytes,
            totalBytes = item.totalBytes,
            progress = item.progressPercent,
            message = null
        )
        if (item.workId.isNotBlank()) {
            runCatching { workManager.cancelWorkById(UUID.fromString(item.workId)) }
        }
        withContext(Dispatchers.IO) {
            runCatching {
                YoutubeDL.getInstance().destroyProcessById(DownloadWorker.processIdFor(item.id))
            }
        }
    }

    suspend fun resumeDownload(item: DownloadEntity): Result<Unit> {
        val remaining = (item.totalBytes - item.downloadedBytes).coerceAtLeast(0L)
        val preflightError = checkDeviceReadiness(remaining)
        if (preflightError != null) return Result.failure(preflightError)

        val workId = scheduleWorker(item.id)
        downloadDao.prepareResume(item.id, workId)
        return Result.success(Unit)
    }

    suspend fun cancelDownload(item: DownloadEntity) {
        downloadDao.markCancelled(
            item.id,
            DownloadErrorMapper.userMessage(context, DownloadErrorType.Cancelled)
        )
        if (item.workId.isNotBlank()) {
            runCatching { workManager.cancelWorkById(UUID.fromString(item.workId)) }
        }
        withContext(Dispatchers.IO) {
            runCatching {
                YoutubeDL.getInstance().destroyProcessById(DownloadWorker.processIdFor(item.id))
            }
            DownloadWorker.deleteTempFilesFor(context, item.id)
        }
    }

    suspend fun retryDownload(item: DownloadEntity): Result<Unit> {
        val preflightError = checkDeviceReadiness(item.totalBytes)
        if (preflightError != null) return Result.failure(preflightError)

        withContext(Dispatchers.IO) {
            DownloadWorker.deleteTempFilesFor(context, item.id)
        }
        val workId = scheduleWorker(item.id)
        downloadDao.prepareRetry(item.id, workId, System.currentTimeMillis())
        return Result.success(Unit)
    }

    suspend fun deleteRecord(item: DownloadEntity, deleteFileToo: Boolean) {
        if (item.downloadStatus().isActive) {
            cancelDownload(item)
        } else {
            withContext(Dispatchers.IO) {
                DownloadWorker.deleteTempFilesFor(context, item.id)
            }
        }
        if (deleteFileToo && !item.mediaStoreUri.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                MediaStoreExporter.deleteExportedFile(context, item.mediaStoreUri)
            }
        }
        downloadDao.deleteById(item.id)
    }

    suspend fun deleteMultipleRecords(
        items: List<DownloadEntity>,
        deleteFilesToo: Boolean = true
    ): Long {
        var freedBytes = 0L
        items.forEach { item ->
            freedBytes += item.fileSizeBytes.coerceAtLeast(0L)
            deleteRecord(item, deleteFileToo = deleteFilesToo)
        }
        return freedBytes
    }

    suspend fun updatePlaybackPosition(downloadId: Long, positionMs: Long) {
        downloadDao.updatePlaybackPosition(downloadId, positionMs.coerceAtLeast(0L))
    }

    private fun checkDeviceReadiness(expectedBytes: Long): IllegalStateException? {
        if (!SystemChecks.isNetworkAvailable(context)) {
            return IllegalStateException(
                DownloadErrorMapper.userMessage(context, DownloadErrorType.NoInternet)
            )
        }
        val required = if (expectedBytes > 0L) {
            expectedBytes + 50L * 1024L * 1024L
        } else {
            150L * 1024L * 1024L
        }
        if (!SystemChecks.hasEnoughStorage(context, required)) {
            return IllegalStateException(
                DownloadErrorMapper.userMessage(context, DownloadErrorType.StorageFull)
            )
        }
        return null
    }

    private fun scheduleWorker(downloadId: Long): String {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(DownloadWorker.KEY_DOWNLOAD_ID to downloadId))
            .setConstraints(constraints)
            .addTag("download_$downloadId")
            .build()

        workManager.enqueue(request)
        return request.id.toString()
    }
}
