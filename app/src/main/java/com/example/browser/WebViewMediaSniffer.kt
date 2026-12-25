package com.example.browser

import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Collections

/**
 * Production network & DOM media sniffer for WebView.
 *
 * Key capabilities:
 * - Intercepts ALL frames (main page + cross-origin iframes) via WebViewClient.shouldInterceptRequest.
 * - Preserves full HTTP headers (Referer, Origin, User-Agent, exact-URL Cookie) for every captured stream.
 * - Probes extensionless and disguised (.txt, .jpg, etc.) URLs asynchronously via Content-Type and 512-byte
 *   #EXTM3U / <MPD header peek without blocking WebView playback.
 * - Silently filters blob: URLs so real underlying .m3u8/.mpd network streams are captured.
 * - Deduplicates rotating-token URLs while keeping the freshest token/headers for downloading.
 */
class WebViewMediaSniffer(
    private val hlsParser: HlsPlaylistParser,
    private val scope: CoroutineScope,
    private val getPageTitle: () -> String,
    private val onMediaUpserted: (CapturedMediaItem, defaultVariantId: String?) -> Unit,
    private val onDrmBlocked: (String) -> Unit
) {

    private val probedCanonicalKeys: MutableSet<String> =
        Collections.synchronizedSet(HashSet<String>())
    private val capturedCanonicalKeys: MutableSet<String> =
        Collections.synchronizedSet(HashSet<String>())
    private val masterVariantCanonicalKeys: MutableSet<String> =
        Collections.synchronizedSet(HashSet<String>())

    // Limit background HEAD/Range probes to keep page & video playback responsive
    private val probeSemaphore = Semaphore(permits = 4)

    fun resetForNewPage() {
        probedCanonicalKeys.clear()
        capturedCanonicalKeys.clear()
        masterVariantCanonicalKeys.clear()
    }

    /**
     * Entry point from WebViewClient.shouldInterceptRequest (fires for main page AND all cross-origin iframes).
     * Never blocks the Chromium IO thread; dispatches candidate inspection asynchronously.
     */
    fun onInterceptedRequest(
        request: WebResourceRequest,
        fallbackUserAgent: String,
        fallbackPageUrl: String?
    ) {
        val url = request.url?.toString().orEmpty()
        if (url.isBlank()) return

        val reqHeaders = request.requestHeaders.orEmpty()
        val accept = headerIgnoreCase(reqHeaders, "Accept")
        val referer = headerIgnoreCase(reqHeaders, "Referer") ?: fallbackPageUrl
        val origin = headerIgnoreCase(reqHeaders, "Origin")
        val ua = headerIgnoreCase(reqHeaders, "User-Agent") ?: fallbackUserAgent

        // Quick reject obvious static assets, ads, segments, and image tags before scheduling a coroutine
        if (!MediaSnifferFilter.shouldProbeForDisguisedMedia(url, accept)) {
            return
        }

        val exactCookie = runCatching {
            CookieManager.getInstance().getCookie(url)
        }.getOrNull()

        val headers = HttpHeadersBundle(
            userAgent = ua,
            referer = referer,
            origin = origin,
            cookie = exactCookie
        )

        inspectCandidate(
            rawUrl = url,
            hintMimeType = accept?.takeIf {
                it.startsWith("video/", ignoreCase = true) ||
                    it.contains("mpegurl", ignoreCase = true) ||
                    it.contains("dash+xml", ignoreCase = true)
            },
            resolutionHint = null,
            headers = headers,
            allowDisguisedPeek = true
        )
    }

    /**
     * Entry point from injected JS (all frames MutationObserver / fetch / XHR / PerformanceObserver).
     */
    fun onJsMediaCandidate(
        rawUrl: String,
        mimeType: String?,
        resolutionHint: String?,
        headers: HttpHeadersBundle
    ) {
        inspectCandidate(
            rawUrl = rawUrl,
            hintMimeType = mimeType,
            resolutionHint = resolutionHint,
            headers = headers,
            allowDisguisedPeek = true
        )
    }

    fun onDrmSignal(reason: String? = null) {
        debugLog(
            url = reason ?: "EME",
            contentType = "DRM",
            referer = null,
            note = "DRM koruması algılandı"
        )
        onDrmBlocked(MediaSnifferFilter.DRM_WARNING_MESSAGE)
    }

    private fun inspectCandidate(
        rawUrl: String,
        hintMimeType: String?,
        resolutionHint: String?,
        headers: HttpHeadersBundle,
        allowDisguisedPeek: Boolean
    ) {
        val canonicalKey = MediaSnifferFilter.canonicalizeUrl(rawUrl)

        // If already captured earlier, silently refresh live token URL + headers without creating a duplicate
        val quickDecision = MediaSnifferFilter.classifyCandidate(rawUrl, hintMimeType)
        when (quickDecision) {
            is SniffDecision.BlockedDrm -> {
                debugLog(rawUrl, hintMimeType, headers.referer, "DRM endpoint engellendi")
                onDrmBlocked(quickDecision.reason)
                return
            }
            is SniffDecision.Captured -> {
                if (canonicalKey in masterVariantCanonicalKeys) return
                if (!probedCanonicalKeys.add(canonicalKey)) {
                    if (canonicalKey in capturedCanonicalKeys) {
                        refreshExistingStreamToken(
                            canonicalKey = canonicalKey,
                            freshUrl = rawUrl,
                            format = quickDecision.format,
                            mimeType = quickDecision.mimeType,
                            resolutionHint = resolutionHint,
                            headers = headers
                        )
                    }
                    return
                }
                scope.launch {
                    probeSemaphore.withPermit {
                        probeAndPublish(
                            rawUrl = rawUrl,
                            canonicalKey = canonicalKey,
                            knownFormat = quickDecision.format,
                            hintMimeType = quickDecision.mimeType,
                            resolutionHint = resolutionHint,
                            headers = headers,
                            allowDisguisedPeek = false
                        )
                    }
                }
            }
            SniffDecision.Ignored -> {
                // Skip blob:, ads, segments, or already-probed extensionless URLs
                if (!allowDisguisedPeek || !probedCanonicalKeys.add(canonicalKey)) return
                scope.launch {
                    probeSemaphore.withPermit {
                        probeAndPublish(
                            rawUrl = rawUrl,
                            canonicalKey = canonicalKey,
                            knownFormat = null,
                            hintMimeType = hintMimeType,
                            resolutionHint = resolutionHint,
                            headers = headers,
                            allowDisguisedPeek = true
                        )
                    }
                }
            }
        }
    }

    private suspend fun probeAndPublish(
        rawUrl: String,
        canonicalKey: String,
        knownFormat: CapturedMediaFormat?,
        hintMimeType: String?,
        resolutionHint: String?,
        headers: HttpHeadersBundle,
        allowDisguisedPeek: Boolean
    ) {
        val probe = hlsParser.probeMedia(
            url = rawUrl,
            headers = headers,
            allowBodyPeekForDisguisedPlaylist = allowDisguisedPeek
        )

        val resolvedUrl = probe.finalUrl ?: rawUrl
        val decision = MediaSnifferFilter.classifyCandidate(
            rawUrl = resolvedUrl,
            contentType = probe.contentType ?: hintMimeType,
            contentLength = probe.contentLengthBytes.takeIf { it > 0L },
            bodyPeek = probe.bodyPeek
        )

        val finalFormat = when (decision) {
            is SniffDecision.BlockedDrm -> {
                debugLog(resolvedUrl, probe.contentType, headers.referer, "DRM içerik tespit edildi")
                onDrmBlocked(decision.reason)
                return
            }
            is SniffDecision.Captured -> decision.format
            SniffDecision.Ignored -> {
                // If probe rejected a tiny direct clip (<100KB), respect the filter
                if (probe.contentLengthBytes in 1L until MediaSnifferFilter.MIN_MEDIA_BYTES) return
                knownFormat ?: return
            }
        }

        val finalCanonical = MediaSnifferFilter.canonicalizeUrl(resolvedUrl)
        if (finalCanonical in masterVariantCanonicalKeys) return

        val responseMime = MediaSnifferFilter.normalizeMime(probe.contentType) ?: hintMimeType
        val title = MediaSnifferFilter.deriveTitle(resolvedUrl, getPageTitle())

        if (finalFormat == CapturedMediaFormat.HLS) {
            when (val hls = hlsParser.parseHlsMaster(resolvedUrl, headers)) {
                is HlsParseResult.DrmProtected -> {
                    debugLog(resolvedUrl, responseMime, headers.referer, "HLS DRM korumalı")
                    onDrmBlocked(hls.reason)
                    return
                }
                is HlsParseResult.MasterPlaylist -> {
                    hls.variants.forEach { variant ->
                        masterVariantCanonicalKeys.add(
                            MediaSnifferFilter.canonicalizeUrl(variant.streamUrl)
                        )
                    }
                    capturedCanonicalKeys.add(finalCanonical)
                    val topEstimated = hls.variants.firstOrNull()?.estimatedSizeBytes ?: 0L
                    debugLog(
                        url = resolvedUrl,
                        contentType = responseMime ?: "application/vnd.apple.mpegurl",
                        referer = headers.referer,
                        note = "HLS Master (${hls.variants.size} kalite, süre=${hls.durationSeconds}s, tahmini=${topEstimated}B)"
                    )
                    val item = CapturedMediaItem(
                        id = finalCanonical,
                        url = resolvedUrl,
                        title = title,
                        format = CapturedMediaFormat.HLS,
                        mimeType = responseMime ?: "application/vnd.apple.mpegurl",
                        resolutionLabel = hls.variants.firstOrNull()?.label ?: resolutionHint,
                        contentLengthBytes = if (topEstimated > 0L) topEstimated else -1L,
                        isEstimatedSize = topEstimated > 0L,
                        durationSeconds = hls.durationSeconds,
                        headers = headers,
                        hlsVariants = hls.variants
                    )
                    onMediaUpserted(item, hls.variants.firstOrNull()?.id)
                    return
                }
                is HlsParseResult.MediaPlaylist -> {
                    if (finalCanonical in masterVariantCanonicalKeys) return
                    capturedCanonicalKeys.add(finalCanonical)
                    debugLog(
                        url = resolvedUrl,
                        contentType = responseMime ?: "application/vnd.apple.mpegurl",
                        referer = headers.referer,
                        note = "HLS Media Playlist (süre=${hls.durationSeconds}s, tahmini=${hls.estimatedSizeBytes}B)"
                    )
                    val item = CapturedMediaItem(
                        id = finalCanonical,
                        url = resolvedUrl,
                        title = title,
                        format = CapturedMediaFormat.HLS,
                        mimeType = responseMime ?: "application/vnd.apple.mpegurl",
                        resolutionLabel = resolutionHint,
                        contentLengthBytes = if (hls.estimatedSizeBytes > 0L) hls.estimatedSizeBytes else -1L,
                        isEstimatedSize = hls.estimatedSizeBytes > 0L,
                        durationSeconds = hls.durationSeconds,
                        headers = headers
                    )
                    onMediaUpserted(item, null)
                    return
                }
                HlsParseResult.Unavailable -> {
                    if (finalCanonical in masterVariantCanonicalKeys) return
                    capturedCanonicalKeys.add(finalCanonical)
                    debugLog(
                        url = resolvedUrl,
                        contentType = responseMime ?: "application/vnd.apple.mpegurl",
                        referer = headers.referer,
                        note = "HLS Media Playlist (fallback)"
                    )
                    val item = CapturedMediaItem(
                        id = finalCanonical,
                        url = resolvedUrl,
                        title = title,
                        format = CapturedMediaFormat.HLS,
                        mimeType = responseMime ?: "application/vnd.apple.mpegurl",
                        resolutionLabel = resolutionHint,
                        contentLengthBytes = -1L,
                        headers = headers
                    )
                    onMediaUpserted(item, null)
                    return
                }
            }
        }

        // Direct video file or DASH manifest
        if (finalFormat.isDirectFile &&
            probe.contentLengthBytes in 1L until MediaSnifferFilter.MIN_MEDIA_BYTES
        ) {
            return
        }

        capturedCanonicalKeys.add(finalCanonical)
        debugLog(
            url = resolvedUrl,
            contentType = responseMime,
            referer = headers.referer,
            note = "Yakalandı (${finalFormat.badge})"
        )
        val item = CapturedMediaItem(
            id = finalCanonical,
            url = resolvedUrl,
            title = title,
            format = finalFormat,
            mimeType = responseMime,
            resolutionLabel = resolutionHint,
            contentLengthBytes = probe.contentLengthBytes,
            headers = headers
        )
        onMediaUpserted(item, null)
    }

    private fun refreshExistingStreamToken(
        canonicalKey: String,
        freshUrl: String,
        format: CapturedMediaFormat,
        mimeType: String?,
        resolutionHint: String?,
        headers: HttpHeadersBundle
    ) {
        debugLog(freshUrl, mimeType, headers.referer, "Token/başlık güncellendi (tekrar eklenmedi)")
        onMediaUpserted(
            CapturedMediaItem(
                id = canonicalKey,
                url = freshUrl,
                title = MediaSnifferFilter.deriveTitle(freshUrl, getPageTitle()),
                format = format,
                mimeType = mimeType,
                resolutionLabel = resolutionHint,
                headers = headers
            ),
            null
        )
    }

    private fun headerIgnoreCase(headers: Map<String, String>, targetName: String): String? {
        headers[targetName]?.let { return it }
        return headers.entries.firstOrNull { it.key.equals(targetName, ignoreCase = true) }?.value
    }

    companion object {
        private const val TAG = "MediaSniffer"

        /**
         * Easily toggleable debug flag. When true, logs captured media URLs, Content-Type,
         * and forwarded Referer header to Logcat. Cookies are NEVER logged.
         */
        const val DEBUG_SNIFFER: Boolean = false

        fun debugLog(url: String, contentType: String?, referer: String?, note: String = "") {
            if (!DEBUG_SNIFFER) return
            val suffix = if (note.isNotBlank()) " [$note]" else ""
            Log.d(
                TAG,
                "Media$suffix | url=$url | contentType=${contentType ?: "unknown"} | referer=${referer ?: "none"}"
            )
        }
    }
}
