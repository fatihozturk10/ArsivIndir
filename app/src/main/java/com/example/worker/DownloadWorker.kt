package com.example.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.ArsivIndirApp
import com.example.R
import com.example.browser.HttpHeadersBundle
import com.example.core.DownloadErrorMapper
import com.example.core.DownloadErrorType
import com.example.core.MediaDownloadType
import com.example.core.SystemChecks
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.data.MediaStoreExporter
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val app: ArsivIndirApp
        get() = applicationContext as ArsivIndirApp

    override suspend fun doWork(): Result {
        val downloadId = inputData.getLong(KEY_DOWNLOAD_ID, -1L)
        if (downloadId <= 0L) return Result.failure()

        val dao = app.container.database.downloadDao()
        val record = dao.getById(downloadId) ?: return Result.failure()

        // If user paused before worker started, exit gracefully without overwriting status
        if (record.downloadStatus() == DownloadStatus.PAUSED ||
            record.downloadStatus() == DownloadStatus.CANCELLED
        ) {
            return Result.success()
        }

        val mediaType = record.downloadMediaType()
        val notificationId = NOTIFICATION_ID_BASE + (downloadId % 10000).toInt()
        ensureNotificationChannel()

        try {
            setForeground(
                createForegroundInfo(
                    notificationId = notificationId,
                    title = record.title,
                    contentText = applicationContext.getString(R.string.status_downloading),
                    progress = record.progressPercent,
                    indeterminate = record.progressPercent == 0
                )
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to promote worker to foreground service", e)
        }

        if (!SystemChecks.isNetworkAvailable(applicationContext)) {
            dao.markPaused(
                id = downloadId,
                downloadedBytes = record.downloadedBytes,
                totalBytes = record.totalBytes,
                progress = record.progressPercent,
                message = applicationContext.getString(R.string.status_paused_network)
            )
            return Result.retry()
        }

        if (!SystemChecks.hasEnoughStorage(applicationContext)) {
            dao.markFailed(
                downloadId,
                DownloadErrorMapper.userMessage(applicationContext, DownloadErrorType.StorageFull)
            )
            return Result.failure()
        }

        return if (record.isDirectHttp && !mediaType.isAudio) {
            executeDirectHttpDownload(record, mediaType, notificationId)
        } else {
            executeYoutubeDlDownload(record, mediaType, notificationId)
        }
    }

    private suspend fun executeDirectHttpDownload(
        record: DownloadEntity,
        mediaType: MediaDownloadType,
        notificationId: Int
    ): Result {
        val dao = app.container.database.downloadDao()
        val downloadId = record.id
        val headers = HttpHeadersBundle(
            userAgent = record.userAgent,
            referer = record.referer,
            origin = record.origin,
            cookie = record.cookie
        )

        val ext = extractDirectExtension(record.sourceUrl, mediaType)

        dao.updateByteProgress(
            id = downloadId,
            status = DownloadStatus.DOWNLOADING.name,
            progress = record.progressPercent,
            speedText = "",
            etaSeconds = -1L,
            downloadedBytes = record.downloadedBytes,
            totalBytes = record.totalBytes,
            supportsRange = record.supportsRange
        )

        val downloader = DirectHttpDownloader(
            context = applicationContext,
            httpClient = app.container.httpClient,
            hlsParser = app.container.hlsPlaylistParser
        )

        val outcome = try {
            downloader.download(
                downloadId = downloadId,
                url = record.sourceUrl,
                extension = ext,
                headers = headers,
                isStopped = { isStopped },
                isPausedRequested = {
                    withContext(NonCancellable) {
                        dao.getById(downloadId)?.downloadStatus() == DownloadStatus.PAUSED
                    }
                },
                onProgress = { snap ->
                    dao.updateByteProgress(
                        id = downloadId,
                        status = DownloadStatus.DOWNLOADING.name,
                        progress = snap.progressPercent,
                        speedText = snap.speedText,
                        etaSeconds = snap.etaSeconds,
                        downloadedBytes = snap.downloadedBytes,
                        totalBytes = snap.totalBytes,
                        supportsRange = snap.supportsRange
                    )
                    val detail = buildNotificationDetail(
                        status = DownloadStatus.DOWNLOADING,
                        progress = snap.progressPercent,
                        speedText = snap.speedText,
                        etaSeconds = snap.etaSeconds
                    )
                    runCatching {
                        setForeground(
                            createForegroundInfo(
                                notificationId = notificationId,
                                title = record.title,
                                contentText = detail,
                                progress = snap.progressPercent,
                                indeterminate = snap.totalBytes <= 0L
                            )
                        )
                    }
                }
            )
        } catch (_: CancellationException) {
            val latest = withContext(NonCancellable) { dao.getById(downloadId) }
            if (latest?.downloadStatus() == DownloadStatus.PAUSED) {
                DirectDownloadOutcome.PausedByUser(
                    downloadedBytes = latest.downloadedBytes,
                    totalBytes = latest.totalBytes,
                    progressPercent = latest.progressPercent
                )
            } else {
                DirectDownloadOutcome.Cancelled
            }
        }

        return when (outcome) {
            is DirectDownloadOutcome.Completed -> {
                try {
                    dao.updateProgress(
                        id = downloadId,
                        status = DownloadStatus.SAVING.name,
                        progress = 100,
                        speedText = "",
                        etaSeconds = 0L
                    )
                    val exported = withContext(Dispatchers.IO) {
                        MediaStoreExporter.exportToDownloads(
                            context = applicationContext,
                            sourceFile = outcome.file,
                            desiredTitle = record.title,
                            mediaType = mediaType
                        )
                    }
                    if (!record.externalSubtitleUrl.isNullOrBlank()) {
                        withContext(Dispatchers.IO) {
                            downloadAndExportExternalSubtitle(
                                subtitleUrl = record.externalSubtitleUrl,
                                headers = headers,
                                baseTitle = record.title
                            )
                        }
                    }
                    dao.markCompleted(
                        id = downloadId,
                        fileSizeBytes = exported.fileSizeBytes,
                        uri = exported.uriString,
                        fileName = exported.displayName
                    )
                    DirectHttpDownloader.deletePartialFilesFor(applicationContext, downloadId)
                    Result.success()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed exporting direct download id=$downloadId", e)
                    dao.markFailed(downloadId, DownloadErrorMapper.userMessage(applicationContext, e))
                    Result.failure()
                }
            }

            is DirectDownloadOutcome.PausedByNetwork -> {
                withContext(NonCancellable) {
                    dao.markPaused(
                        id = downloadId,
                        downloadedBytes = outcome.downloadedBytes,
                        totalBytes = outcome.totalBytes,
                        progress = outcome.progressPercent,
                        message = applicationContext.getString(R.string.status_paused_network)
                    )
                }
                // WorkManager has NetworkType.CONNECTED constraint, so retry resumes automatically on reconnect
                Result.retry()
            }

            is DirectDownloadOutcome.PausedByUser -> {
                withContext(NonCancellable) {
                    dao.markPaused(
                        id = downloadId,
                        downloadedBytes = outcome.downloadedBytes,
                        totalBytes = outcome.totalBytes,
                        progress = outcome.progressPercent,
                        message = null
                    )
                }
                Result.success()
            }

            DirectDownloadOutcome.Cancelled -> {
                var wasPaused = false
                withContext(NonCancellable) {
                    val latest = dao.getById(downloadId)?.downloadStatus()
                    if (latest == DownloadStatus.PAUSED) {
                        wasPaused = true
                    } else {
                        DirectHttpDownloader.deletePartialFilesFor(applicationContext, downloadId)
                        dao.markCancelledIfNotPaused(
                            downloadId,
                            DownloadErrorMapper.userMessage(applicationContext, DownloadErrorType.Cancelled)
                        )
                    }
                }
                if (wasPaused) Result.success() else Result.failure()
            }

            is DirectDownloadOutcome.Failed -> {
                withContext(NonCancellable) {
                    DirectHttpDownloader.deletePartialFilesFor(applicationContext, downloadId)
                    dao.markFailed(
                        downloadId,
                        DownloadErrorMapper.userMessage(applicationContext, outcome.errorType)
                    )
                }
                Result.failure()
            }
        }
    }

    private suspend fun executeYoutubeDlDownload(
        record: DownloadEntity,
        mediaType: MediaDownloadType,
        notificationId: Int
    ): Result {
        val dao = app.container.database.downloadDao()
        val downloadId = record.id
        val processId = processIdFor(downloadId)

        if (!app.container.engineInitializer.ensureInitialized()) {
            dao.markFailed(
                downloadId,
                DownloadErrorMapper.userMessage(applicationContext, DownloadErrorType.EngineNotReady)
            )
            return Result.failure()
        }

        // Persist job temp dir in cache so yt-dlp -c (--continue) can resume partial HLS/file segments
        val tempDir = File(applicationContext.cacheDir, "downloads/job_$downloadId")
        if (!tempDir.exists()) tempDir.mkdirs()

        var keepPartialFiles = false

        return try {
            dao.updateProgress(
                id = downloadId,
                status = DownloadStatus.DOWNLOADING.name,
                progress = record.progressPercent,
                speedText = "",
                etaSeconds = -1L
            )

            val safeBaseName = SystemChecks.sanitizeFileName(record.title)
            val request = buildYoutubeDlRequest(
                record = record,
                mediaType = mediaType,
                outputTemplate = File(tempDir, "$safeBaseName.%(ext)s").absolutePath
            )

            var lastUpdateMillis = 0L
            var latestSpeed = ""
            var latestProgress = record.progressPercent
            var latestTotalBytes = record.totalBytes.coerceAtLeast(0L)

            withContext(Dispatchers.IO) {
                YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                    if (isStopped) {
                        YoutubeDL.getInstance().destroyProcessById(processId)
                        return@execute
                    }
                    val parsed = DownloadProgressParser.parseLine(line, latestSpeed)
                    latestSpeed = parsed.speedText
                    if (parsed.totalBytes > 0L) {
                        latestTotalBytes = parsed.totalBytes
                    }
                    val clampedProgress = progress.toInt().coerceIn(0, 100)
                    latestProgress = clampedProgress
                    val estimatedDownloaded = if (latestTotalBytes > 0L) {
                        (latestTotalBytes * clampedProgress) / 100L
                    } else {
                        0L
                    }
                    val now = System.currentTimeMillis()
                    val shouldEmit = (now - lastUpdateMillis) >= 450L ||
                        parsed.status == DownloadStatus.PROCESSING ||
                        clampedProgress >= 100

                    if (shouldEmit) {
                        lastUpdateMillis = now
                        runBlocking {
                            dao.updateByteProgress(
                                id = downloadId,
                                status = parsed.status.name,
                                progress = clampedProgress,
                                speedText = parsed.speedText,
                                etaSeconds = etaInSeconds,
                                downloadedBytes = estimatedDownloaded,
                                totalBytes = latestTotalBytes,
                                supportsRange = true
                            )
                            val detailText = buildNotificationDetail(
                                status = parsed.status,
                                progress = clampedProgress,
                                speedText = parsed.speedText,
                                etaSeconds = etaInSeconds
                            )
                            runCatching {
                                setForeground(
                                    createForegroundInfo(
                                        notificationId = notificationId,
                                        title = record.title,
                                        contentText = detailText,
                                        progress = clampedProgress,
                                        indeterminate = parsed.status == DownloadStatus.PROCESSING
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (isStopped) {
                throw CancellationException("Worker stopped")
            }

            dao.updateProgress(
                id = downloadId,
                status = DownloadStatus.SAVING.name,
                progress = 100,
                speedText = "",
                etaSeconds = 0L
            )

            val outputFile = locateOutputFile(tempDir, mediaType)
                ?: throw IllegalStateException("Çıktı dosyası oluşturulamadı.")

            val exported = withContext(Dispatchers.IO) {
                MediaStoreExporter.exportToDownloads(
                    context = applicationContext,
                    sourceFile = outputFile,
                    desiredTitle = record.title,
                    mediaType = mediaType
                )
            }

            if (record.downloadSubtitles) {
                withContext(Dispatchers.IO) {
                    exportSubtitleFiles(tempDir, record.title)
                }
            }
            if (!record.externalSubtitleUrl.isNullOrBlank()) {
                val headersBundle = HttpHeadersBundle(
                    userAgent = record.userAgent,
                    referer = record.referer,
                    origin = record.origin,
                    cookie = record.cookie
                )
                withContext(Dispatchers.IO) {
                    downloadAndExportExternalSubtitle(
                        subtitleUrl = record.externalSubtitleUrl,
                        headers = headersBundle,
                        baseTitle = record.title
                    )
                }
            }

            dao.markCompleted(
                id = downloadId,
                fileSizeBytes = exported.fileSizeBytes,
                uri = exported.uriString,
                fileName = exported.displayName
            )

            Result.success()
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                val latestStatus = dao.getById(downloadId)?.downloadStatus()
                if (latestStatus == DownloadStatus.PAUSED) {
                    keepPartialFiles = true
                } else {
                    dao.markCancelledIfNotPaused(
                        downloadId,
                        DownloadErrorMapper.userMessage(applicationContext, DownloadErrorType.Cancelled)
                    )
                }
            }
            if (keepPartialFiles) Result.success() else Result.failure()
        } catch (e: Exception) {
            Log.e(TAG, "Download failed for id=$downloadId", e)
            var shouldRetryNetwork = false
            withContext(NonCancellable) {
                val latestStatus = dao.getById(downloadId)?.downloadStatus()
                if (latestStatus == DownloadStatus.PAUSED) {
                    keepPartialFiles = true
                } else if (isStopped) {
                    dao.markCancelledIfNotPaused(
                        downloadId,
                        DownloadErrorMapper.userMessage(applicationContext, DownloadErrorType.Cancelled)
                    )
                } else if (!SystemChecks.isNetworkAvailable(applicationContext)) {
                    keepPartialFiles = true
                    shouldRetryNetwork = true
                    val currentProgress = dao.getById(downloadId)?.progressPercent ?: 0
                    dao.markPaused(
                        id = downloadId,
                        downloadedBytes = 0L,
                        totalBytes = 0L,
                        progress = currentProgress,
                        message = applicationContext.getString(R.string.status_paused_network)
                    )
                } else {
                    dao.markFailed(
                        downloadId,
                        DownloadErrorMapper.userMessage(applicationContext, e)
                    )
                }
            }
            when {
                shouldRetryNetwork -> Result.retry()
                keepPartialFiles -> Result.success()
                else -> Result.failure()
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                if (!keepPartialFiles) {
                    runCatching { tempDir.deleteRecursively() }
                }
            }
        }
    }

    private fun buildYoutubeDlRequest(
        record: DownloadEntity,
        mediaType: MediaDownloadType,
        outputTemplate: String
    ): YoutubeDLRequest {
        return YoutubeDLRequest(record.sourceUrl).apply {
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("--newline")
            addOption("--continue")
            addOption("-o", outputTemplate)

            // Forward all sanitized WebView session headers (User-Agent, Referer, Origin, Cookie) to prevent 403
            val headersBundle = HttpHeadersBundle(
                userAgent = record.userAgent,
                referer = record.referer,
                origin = record.origin,
                cookie = record.cookie
            )
            HttpHeaderFormatter.sanitizedEntries(headersBundle).forEach { (name, value) ->
                addOption("--add-header", "$name:$value")
            }

            // Also ensure FFmpeg receives CRLF-formatted -headers and -user_agent if invoked for HLS/DASH
            val ffmpegArgs = HttpHeaderFormatter.buildFfmpegInputArgs(headersBundle)
            if (ffmpegArgs.isNotEmpty()) {
                val formattedArg = ffmpegArgs.joinToString(" ") { token ->
                    if (token.any { it.isWhitespace() || it == '\r' || it == '\n' }) {
                        "\"${token.replace("\"", "\\\"")}\""
                    } else {
                        token
                    }
                }
                addOption("--downloader-args", "ffmpeg_i:$formattedArg")
            }

            when (mediaType) {
                MediaDownloadType.VIDEO_MP4 -> {
                    val selector = record.formatSelector.ifBlank {
                        "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best"
                    }
                    addOption("-f", selector)
                    addOption("--merge-output-format", "mp4")
                    if (record.downloadSubtitles) {
                        addOption("--write-subs")
                        addOption("--write-auto-subs")
                        addOption("--sub-langs", "tr.*,en.*,tr,en")
                        addOption("--convert-subs", "srt")
                    }
                }

                MediaDownloadType.AUDIO_M4A -> {
                    addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
                    addOption("-x")
                    addOption("--audio-format", "m4a")
                    addOption("--audio-quality", "0")
                }

                MediaDownloadType.AUDIO_MP3 -> {
                    addOption("-f", "bestaudio/best")
                    addOption("-x")
                    addOption("--audio-format", "mp3")
                    addOption("--audio-quality", "192K")
                }
            }
        }
    }

    private fun exportSubtitleFiles(tempDir: File, baseTitle: String) {
        val subtitleFiles = tempDir.listFiles()
            ?.filter { file ->
                file.isFile && file.length() > 0L &&
                    (file.extension.equals("srt", ignoreCase = true) ||
                        file.extension.equals("vtt", ignoreCase = true))
            }
            .orEmpty()

        subtitleFiles.forEach { subFile ->
            runCatching {
                val langSuffix = subFile.nameWithoutExtension
                    .substringAfterLast('.', missingDelimiterValue = "")
                    .takeIf { it.length in 2..6 && it.all { ch -> ch.isLetterOrDigit() || ch == '-' } }
                val subTitle = if (langSuffix != null) "${baseTitle}_${langSuffix}" else baseTitle
                MediaStoreExporter.exportSubtitleToDownloads(
                    context = applicationContext,
                    sourceFile = subFile,
                    desiredTitle = subTitle
                )
            }.onFailure { err ->
                Log.w(TAG, "Failed exporting subtitle ${subFile.name}", err)
            }
        }
    }

    private fun downloadAndExportExternalSubtitle(
        subtitleUrl: String,
        headers: HttpHeadersBundle,
        baseTitle: String
    ) {
        if (SystemChecks.extractValidUrl(subtitleUrl) == null) return
        // Skip HLS subtitle playlists here because yt-dlp --write-subs handles them natively
        if (subtitleUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) return

        runCatching {
            val req = Request.Builder()
                .url(subtitleUrl)
                .apply {
                    SystemChecks.sanitizeHeaderValue(headers.userAgent)?.let { header("User-Agent", it) }
                    SystemChecks.sanitizeHeaderValue(headers.referer)?.let { header("Referer", it) }
                    SystemChecks.sanitizeHeaderValue(headers.origin)?.let { header("Origin", it) }
                    SystemChecks.sanitizeHeaderValue(headers.cookie)?.let { header("Cookie", it) }
                }
                .get()
                .build()

            app.container.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val bodyBytes = resp.body?.bytes() ?: return@use
                if (bodyBytes.isEmpty() || bodyBytes.size > 5 * 1024 * 1024) return@use

                val ext = if (subtitleUrl.substringBefore('?').endsWith(".srt", ignoreCase = true)) {
                    "srt"
                } else {
                    "vtt"
                }
                val tempSub = File.createTempFile("arsiv_sub_", ".$ext", applicationContext.cacheDir)
                try {
                    tempSub.writeBytes(bodyBytes)
                    MediaStoreExporter.exportSubtitleToDownloads(
                        context = applicationContext,
                        sourceFile = tempSub,
                        desiredTitle = "${baseTitle}_altyazi"
                    )
                } finally {
                    runCatching { tempSub.delete() }
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed downloading external subtitle from $subtitleUrl", err)
        }
    }

    private fun extractDirectExtension(url: String, mediaType: MediaDownloadType): String {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".webm") -> "webm"
            path.endsWith(".mov") -> "mov"
            path.endsWith(".mp4") || path.endsWith(".m4v") -> "mp4"
            else -> mediaType.extension
        }
    }

    private fun locateOutputFile(tempDir: File, mediaType: MediaDownloadType): File? {
        val candidates = tempDir.listFiles()
            ?.filter {
                it.isFile &&
                    !it.name.endsWith(".part") &&
                    !it.name.endsWith(".ytdl") &&
                    !it.extension.equals("srt", ignoreCase = true) &&
                    !it.extension.equals("vtt", ignoreCase = true) &&
                    it.length() > 0L
            }
            .orEmpty()
        return candidates.firstOrNull { it.extension.equals(mediaType.extension, ignoreCase = true) }
            ?: candidates.maxByOrNull { it.length() }
    }

    private fun buildNotificationDetail(
        status: DownloadStatus,
        progress: Int,
        speedText: String,
        etaSeconds: Long
    ): String {
        return when (status) {
            DownloadStatus.PROCESSING -> applicationContext.getString(R.string.status_processing)
            DownloadStatus.SAVING -> applicationContext.getString(R.string.status_saving)
            else -> buildString {
                append("$progress%")
                if (speedText.isNotBlank()) append(" • $speedText")
                val eta = SystemChecks.formatEta(etaSeconds)
                if (eta.isNotBlank()) append(" • $eta")
            }
        }
    }

    private fun createForegroundInfo(
        notificationId: Int,
        title: String,
        contentText: String,
        progress: Int,
        indeterminate: Boolean
    ): ForegroundInfo {
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress, indeterminate)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                applicationContext.getString(R.string.action_cancel),
                cancelIntent
            )
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = applicationContext.getString(R.string.notification_channel_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val TAG = "DownloadWorker"
        const val KEY_DOWNLOAD_ID = "download_id"
        private const val CHANNEL_ID = "arsivindir_downloads"
        private const val NOTIFICATION_ID_BASE = 4100

        fun processIdFor(downloadId: Long): String = "arsivindir_dl_$downloadId"

        fun deleteTempFilesFor(context: Context, downloadId: Long) {
            DirectHttpDownloader.deletePartialFilesFor(context, downloadId)
            runCatching {
                File(context.cacheDir, "downloads/job_$downloadId").deleteRecursively()
            }
        }
    }
}
