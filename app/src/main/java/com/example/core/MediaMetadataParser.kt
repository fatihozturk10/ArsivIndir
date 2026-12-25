package com.example.core

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoFormat
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaMetadataParser(
    private val context: Context,
    private val engineInitializer: EngineInitializer
) {

    suspend fun analyzeUrl(rawInput: String): Result<MediaInfo> = withContext(Dispatchers.IO) {
        if (rawInput.isBlank()) {
            return@withContext Result.failure(
                TypedDownloadException(DownloadErrorType.EmptyUrl)
            )
        }
        val cleanUrl = SystemChecks.extractValidUrl(rawInput)
            ?: return@withContext Result.failure(
                TypedDownloadException(DownloadErrorType.InvalidUrl)
            )

        if (!SystemChecks.isNetworkAvailable(context)) {
            return@withContext Result.failure(
                TypedDownloadException(DownloadErrorType.NoInternet)
            )
        }

        if (!engineInitializer.ensureInitialized()) {
            return@withContext Result.failure(
                TypedDownloadException(DownloadErrorType.EngineNotReady)
            )
        }

        try {
            // Strictly public, non-DRM metadata fetch without cookies or login credentials
            val request = YoutubeDLRequest(cleanUrl).apply {
                addOption("--no-playlist")
                addOption("--skip-download")
                addOption("--no-warnings")
            }
            val info: VideoInfo = YoutubeDL.getInstance().getInfo(request)
            Result.success(mapVideoInfo(cleanUrl, info))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapVideoInfo(sourceUrl: String, info: VideoInfo): MediaInfo {
        val formats = info.formats.orEmpty()
        val bestAudioSize = formats
            .filter { isAudioOnlyFormat(it) }
            .maxOfOrNull { formatSize(it) } ?: 0L

        val videoQualities = extractVideoQualities(formats, bestAudioSize)
        val safeTitle = info.title?.trim().takeUnless { it.isNullOrBlank() } ?: "İsimsiz Medya"
        val uploader = info.uploader?.trim().takeUnless { it.isNullOrBlank() }
            ?: info.extractor?.trim().orEmpty()

        return MediaInfo(
            sourceUrl = sourceUrl,
            title = safeTitle,
            uploader = uploader,
            extractor = info.extractor.orEmpty(),
            thumbnailUrl = info.thumbnail?.takeIf { it.isNotBlank() },
            durationSeconds = info.duration.toLong().coerceAtLeast(0L),
            videoQualities = videoQualities,
            estimatedAudioBytes = bestAudioSize
        )
    }

    private fun extractVideoQualities(
        formats: List<VideoFormat>,
        bestAudioSize: Long
    ): List<VideoQualityOption> {
        val videoFormats = formats.filter { fmt ->
            val vcodec = fmt.vcodec.orEmpty()
            fmt.height > 0 && vcodec != "none"
        }

        val groupedByHeight = videoFormats
            .groupBy { normalizeHeightBucket(it.height) }
            .filterKeys { it >= 144 }
            .entries
            .sortedByDescending { it.key }

        if (groupedByHeight.isEmpty()) {
            return listOf(
                VideoQualityOption(
                    id = "best_mp4",
                    label = "En İyi MP4",
                    height = 1080,
                    fps = null,
                    estimatedSizeBytes = 0L,
                    formatSelector = "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best"
                )
            )
        }

        return groupedByHeight.take(6).map { (heightBucket, bucketFormats) ->
            val preferred = bucketFormats
                .sortedWith(
                    compareByDescending<VideoFormat> { it.ext.equals("mp4", ignoreCase = true) }
                        .thenByDescending { formatSize(it) }
                )
                .first()

            val videoSize = formatSize(preferred)
            val isMuxed = preferred.acodec != null && preferred.acodec != "none"
            val totalEstimated = when {
                videoSize <= 0L -> 0L
                isMuxed -> videoSize
                else -> videoSize + bestAudioSize
            }
            val fpsValue = preferred.fps.takeIf { it >= 50 }
            val label = buildString {
                append("${heightBucket}p")
                if (fpsValue != null) append(" ${fpsValue}fps")
            }

            VideoQualityOption(
                id = "h_$heightBucket",
                label = label,
                height = heightBucket,
                fps = fpsValue,
                estimatedSizeBytes = totalEstimated,
                formatSelector = "bestvideo[height<=$heightBucket][ext=mp4]+bestaudio[ext=m4a]" +
                    "/bestvideo[height<=$heightBucket]+bestaudio" +
                    "/best[height<=$heightBucket][ext=mp4]" +
                    "/best[height<=$heightBucket]/best"
            )
        }
    }

    private fun isAudioOnlyFormat(format: VideoFormat): Boolean {
        val vcodec = format.vcodec.orEmpty()
        val acodec = format.acodec.orEmpty()
        return (vcodec == "none" || vcodec.isBlank()) && acodec.isNotBlank() && acodec != "none"
    }

    private fun formatSize(format: VideoFormat): Long {
        return when {
            format.fileSize > 0L -> format.fileSize
            format.fileSizeApproximate > 0L -> format.fileSizeApproximate
            else -> 0L
        }
    }

    private fun normalizeHeightBucket(rawHeight: Int): Int {
        return when {
            rawHeight >= 2000 -> 2160
            rawHeight >= 1350 -> 1440
            rawHeight >= 1000 -> 1080
            rawHeight >= 680 -> 720
            rawHeight >= 450 -> 480
            rawHeight >= 330 -> 360
            rawHeight >= 220 -> 240
            else -> rawHeight
        }
    }
}

class TypedDownloadException(val errorType: DownloadErrorType) : Exception(errorType.toString())
