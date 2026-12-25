package com.example.browser

import android.content.Context
import com.example.core.DownloadErrorMapper
import com.example.core.DownloadErrorType
import com.example.core.MediaInfo
import com.example.core.MediaMetadataParser
import com.example.core.SystemChecks
import com.example.core.TypedDownloadException
import com.example.core.VideoQualityOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 3-Tier Unified Link Resolver:
 * 1) Direct media file / HLS / DASH or lightweight HTML extraction (og:video, <video>, <source>, JSON-LD)
 * 2) Existing yt-dlp engine (MediaMetadataParser)
 * 3) Invisible headless WebView sniffer (15s timeout) for JS-rendered dynamic SPA pages
 */
class UnifiedLinkResolver(
    private val context: Context,
    private val hlsParser: HlsPlaylistParser,
    private val htmlExtractor: HtmlVideoExtractor,
    private val metadataParser: MediaMetadataParser,
    private val headlessSniffer: HeadlessWebViewSniffer
) {

    suspend fun resolve(rawInput: String): Result<MediaInfo> {
        if (rawInput.isBlank()) {
            return Result.failure(TypedDownloadException(DownloadErrorType.EmptyUrl))
        }
        val trimmed = rawInput.trim()
        if (trimmed.startsWith("blob:", ignoreCase = true) ||
            trimmed.startsWith("mediasource:", ignoreCase = true)
        ) {
            return Result.failure(TypedDownloadException(DownloadErrorType.DrmOrProtected))
        }

        val cleanUrl = SystemChecks.extractValidUrl(trimmed)
            ?: return Result.failure(TypedDownloadException(DownloadErrorType.InvalidUrl))

        if (!SystemChecks.isNetworkAvailable(context)) {
            return Result.failure(TypedDownloadException(DownloadErrorType.NoInternet))
        }

        // --- TIER 1: Direct Media URL or Lightweight HTML Parsing ---
        val tier1Result = tryTier1DirectOrHtml(cleanUrl)
        if (tier1Result != null) {
            return tier1Result
        }

        // --- TIER 2: Existing yt-dlp Engine ---
        val ytDlpResult = metadataParser.analyzeUrl(cleanUrl)
        if (ytDlpResult.isSuccess) {
            return ytDlpResult
        }
        val ytDlpError = ytDlpResult.exceptionOrNull()
        val ytDlpType = if (ytDlpError is TypedDownloadException) {
            ytDlpError.errorType
        } else {
            DownloadErrorMapper.classify(ytDlpError, context)
        }
        if (ytDlpType == DownloadErrorType.DrmOrProtected || ytDlpType == DownloadErrorType.NoInternet) {
            return Result.failure(TypedDownloadException(ytDlpType))
        }

        // --- TIER 3: Invisible Headless WebView Fallback (15s Timeout) ---
        val sniffResult = runCatching {
            headlessSniffer.sniffPage(cleanUrl, HeadlessWebViewSniffer.DEFAULT_TIMEOUT_MS)
        }.getOrNull()

        if (sniffResult != null) {
            val bestCandidate = sniffResult.capturedCandidates.firstOrNull()
            if (bestCandidate != null) {
                return buildMediaInfoFromCaptured(
                    url = bestCandidate.url,
                    format = bestCandidate.format,
                    title = bestCandidate.title.ifBlank {
                        MediaSnifferFilter.deriveTitle(bestCandidate.url, sniffResult.pageTitle)
                    },
                    thumbnailUrl = null,
                    headers = bestCandidate.headers
                )
            }
            if (sniffResult.drmDetected) {
                return Result.failure(TypedDownloadException(DownloadErrorType.DrmOrProtected))
            }
        }

        return ytDlpResult
    }

    private suspend fun tryTier1DirectOrHtml(cleanUrl: String): Result<MediaInfo>? =
        withContext(Dispatchers.IO) {
            // 1A: URL itself is already a direct video/HLS/DASH resource
            when (val directDecision = MediaSnifferFilter.classifyCandidate(cleanUrl)) {
                is SniffDecision.BlockedDrm -> {
                    return@withContext Result.failure(TypedDownloadException(DownloadErrorType.DrmOrProtected))
                }
                is SniffDecision.Captured -> {
                    return@withContext buildMediaInfoFromCaptured(
                        url = cleanUrl,
                        format = directDecision.format,
                        title = MediaSnifferFilter.deriveTitle(cleanUrl, null),
                        thumbnailUrl = null,
                        headers = HttpHeadersBundle()
                    )
                }
                SniffDecision.Ignored -> Unit
            }

            // 1B: Lightweight HEAD probe to catch extensionless direct media URLs
            val probe = hlsParser.probeMedia(cleanUrl)
            if (!probe.contentType.isNullOrBlank()) {
                when (val mimeDecision = MediaSnifferFilter.classifyCandidate(
                    rawUrl = probe.finalUrl ?: cleanUrl,
                    contentType = probe.contentType,
                    contentLength = probe.contentLengthBytes.takeIf { it > 0L }
                )) {
                    is SniffDecision.BlockedDrm -> {
                        return@withContext Result.failure(TypedDownloadException(DownloadErrorType.DrmOrProtected))
                    }
                    is SniffDecision.Captured -> {
                        val finalUrl = probe.finalUrl ?: cleanUrl
                        return@withContext buildMediaInfoFromCaptured(
                            url = finalUrl,
                            format = mimeDecision.format,
                            title = MediaSnifferFilter.deriveTitle(finalUrl, null),
                            thumbnailUrl = null,
                            headers = HttpHeadersBundle(),
                            knownSizeBytes = probe.contentLengthBytes
                        )
                    }
                    SniffDecision.Ignored -> Unit
                }
            }

            // 1C: Lightweight HTML parse (og:video, <video>, <source>, JSON-LD)
            val htmlMedia = htmlExtractor.fetchAndExtract(cleanUrl) ?: return@withContext null
            val firstMediaUrl = htmlMedia.mediaUrls.firstOrNull()
            if (firstMediaUrl != null) {
                val decision = MediaSnifferFilter.classifyCandidate(firstMediaUrl)
                if (decision is SniffDecision.Captured) {
                    return@withContext buildMediaInfoFromCaptured(
                        url = firstMediaUrl,
                        format = decision.format,
                        title = htmlMedia.title?.let { SystemChecks.sanitizeFileName(it) }
                            ?: MediaSnifferFilter.deriveTitle(firstMediaUrl, null),
                        thumbnailUrl = htmlMedia.thumbnailUrl,
                        headers = HttpHeadersBundle(referer = cleanUrl)
                    )
                }
            }

            null
        }

    private suspend fun buildMediaInfoFromCaptured(
        url: String,
        format: CapturedMediaFormat,
        title: String,
        thumbnailUrl: String?,
        headers: HttpHeadersBundle,
        knownSizeBytes: Long = -1L
    ): Result<MediaInfo> {
        if (format == CapturedMediaFormat.HLS) {
            return when (val hls = hlsParser.parseHlsMaster(url, headers)) {
                is HlsParseResult.DrmProtected -> {
                    Result.failure(TypedDownloadException(DownloadErrorType.DrmOrProtected))
                }
                is HlsParseResult.MasterPlaylist -> {
                    val qualities = hls.variants.map { variant ->
                        VideoQualityOption(
                            id = variant.id,
                            label = variant.label,
                            height = variant.height,
                            fps = null,
                            estimatedSizeBytes = variant.estimatedSizeBytes,
                            formatSelector = "best",
                            directStreamUrl = variant.streamUrl
                        )
                    }
                    Result.success(
                        MediaInfo(
                            sourceUrl = url,
                            title = title,
                            uploader = "HLS Akış",
                            extractor = "hls",
                            thumbnailUrl = thumbnailUrl,
                            durationSeconds = hls.durationSeconds,
                            videoQualities = qualities,
                            estimatedAudioBytes = 0L,
                            isDirectHttp = false,
                            httpHeaders = headers
                        )
                    )
                }
                is HlsParseResult.MediaPlaylist -> {
                    Result.success(
                        MediaInfo(
                            sourceUrl = url,
                            title = title,
                            uploader = "HLS Akış",
                            extractor = "hls",
                            thumbnailUrl = thumbnailUrl,
                            durationSeconds = hls.durationSeconds,
                            videoQualities = listOf(
                                VideoQualityOption(
                                    id = "hls_best",
                                    label = "HLS • En İyi",
                                    height = 1080,
                                    fps = null,
                                    estimatedSizeBytes = hls.estimatedSizeBytes,
                                    formatSelector = "best",
                                    directStreamUrl = url
                                )
                            ),
                            estimatedAudioBytes = 0L,
                            isDirectHttp = false,
                            httpHeaders = headers
                        )
                    )
                }
                HlsParseResult.Unavailable -> {
                    Result.success(
                        MediaInfo(
                            sourceUrl = url,
                            title = title,
                            uploader = "HLS Akış",
                            extractor = "hls",
                            thumbnailUrl = thumbnailUrl,
                            durationSeconds = 0L,
                            videoQualities = listOf(
                                VideoQualityOption(
                                    id = "hls_best",
                                    label = "HLS • En İyi",
                                    height = 1080,
                                    fps = null,
                                    estimatedSizeBytes = 0L,
                                    formatSelector = "best",
                                    directStreamUrl = url
                                )
                            ),
                            estimatedAudioBytes = 0L,
                            isDirectHttp = false,
                            httpHeaders = headers
                        )
                    )
                }
            }
        }

        val sizeBytes = if (knownSizeBytes > 0L) {
            knownSizeBytes
        } else {
            hlsParser.probeMedia(url, headers).contentLengthBytes.coerceAtLeast(0L)
        }

        val isDirect = format.isDirectFile
        return Result.success(
            MediaInfo(
                sourceUrl = url,
                title = title,
                uploader = if (isDirect) "Doğrudan ${format.badge}" else "${format.badge} Akış",
                extractor = format.badge.lowercase(),
                thumbnailUrl = thumbnailUrl,
                durationSeconds = 0L,
                videoQualities = listOf(
                    VideoQualityOption(
                        id = "direct_${format.badge.lowercase()}",
                        label = "Orijinal (${format.badge})",
                        height = 1080,
                        fps = null,
                        estimatedSizeBytes = sizeBytes,
                        formatSelector = "best",
                        directStreamUrl = url
                    )
                ),
                estimatedAudioBytes = 0L,
                isDirectHttp = isDirect,
                httpHeaders = headers
            )
        )
    }
}
