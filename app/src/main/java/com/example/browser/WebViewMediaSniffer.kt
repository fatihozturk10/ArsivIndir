package com.example.browser

import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Collections

class WebViewMediaSniffer(
    private val hlsParser: HlsPlaylistParser,
    private val scope: CoroutineScope,
    private val getPageTitle: () -> String,
    private val getPagePoster: () -> String? = { null },
    private val getPageContextHint: () -> String? = { null },
    private val onMediaUpserted: (CapturedMediaItem, defaultVariantId: String?, childManifestKeys: Set<String>) -> Unit,
    private val onSubtitleCaptured: (CapturedSubtitleTrack) -> Unit = {},
    private val onDrmBlocked: (String) -> Unit
) {

    private val probedCanonicalKeys: MutableSet<String> =
        Collections.synchronizedSet(HashSet<String>())
    private val capturedCanonicalKeys: MutableSet<String> =
        Collections.synchronizedSet(HashSet<String>())
    private val masterVariantCanonicalKeys: MutableSet<String> =
        Collections.synchronizedSet(HashSet<String>())

    private val probeSemaphore = Semaphore(permits = 4)

    fun resetForNewPage() {
        probedCanonicalKeys.clear()
        capturedCanonicalKeys.clear()
        masterVariantCanonicalKeys.clear()
    }

    fun onInterceptedRequest(
        request: WebResourceRequest,
        fallbackUserAgent: String,
        fallbackPageUrl: String?
    ) {
        val url = request.url?.toString().orEmpty()
        if (url.isBlank()) return

        val reqHeaders = request.requestHeaders.orEmpty()
        val accept = headerIgnoreCase(reqHeaders, "Accept")

        // Capture external .vtt / .srt subtitle requests directly
        MediaSnifferFilter.detectSubtitleCandidate(url, accept)?.let { subTrack ->
            onSubtitleCaptured(subTrack)
            return
        }

        val referer = headerIgnoreCase(reqHeaders, "Referer") ?: fallbackPageUrl
        val origin = headerIgnoreCase(reqHeaders, "Origin")
        val ua = headerIgnoreCase(reqHeaders, "User-Agent") ?: fallbackUserAgent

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
            posterHint = null,
            durationHintSec = 0L,
            contextHint = null,
            headers = headers,
            allowDisguisedPeek = true
        )
    }

    fun onJsMediaCandidate(
        rawUrl: String,
        mimeType: String?,
        resolutionHint: String?,
        headers: HttpHeadersBundle,
        posterHint: String? = null,
        durationHintSec: Long = 0L,
        contextHint: String? = null
    ) {
        MediaSnifferFilter.detectSubtitleCandidate(rawUrl, mimeType)?.let { subTrack ->
            onSubtitleCaptured(subTrack)
            return
        }

        inspectCandidate(
            rawUrl = rawUrl,
            hintMimeType = mimeType,
            resolutionHint = resolutionHint,
            posterHint = posterHint,
            durationHintSec = durationHintSec,
            contextHint = contextHint,
            headers = headers,
            allowDisguisedPeek = true
        )
    }

    fun onJsSubtitleCandidate(rawUrl: String, lang: String?, label: String?) {
        MediaSnifferFilter.detectSubtitleCandidate(
            rawUrl = rawUrl,
            explicitLabel = label,
            explicitLang = lang
        )?.let { track ->
            onSubtitleCaptured(track)
        }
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
        posterHint: String?,
        durationHintSec: Long,
        contextHint: String?,
        headers: HttpHeadersBundle,
        allowDisguisedPeek: Boolean
    ) {
        val canonicalKey = MediaSnifferFilter.canonicalizeUrl(rawUrl)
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
                            posterHint = posterHint,
                            durationHintSec = durationHintSec,
                            contextHint = contextHint,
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
                            posterHint = posterHint,
                            durationHintSec = durationHintSec,
                            contextHint = contextHint,
                            headers = headers,
                            allowDisguisedPeek = false
                        )
                    }
                }
            }
            SniffDecision.Ignored -> {
                if (!allowDisguisedPeek || !probedCanonicalKeys.add(canonicalKey)) return
                scope.launch {
                    probeSemaphore.withPermit {
                        probeAndPublish(
                            rawUrl = rawUrl,
                            canonicalKey = canonicalKey,
                            knownFormat = null,
                            hintMimeType = hintMimeType,
                            resolutionHint = resolutionHint,
                            posterHint = posterHint,
                            durationHintSec = durationHintSec,
                            contextHint = contextHint,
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
        posterHint: String?,
        durationHintSec: Long,
        contextHint: String?,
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
                if (probe.contentLengthBytes in 1L until MediaSnifferFilter.MIN_MEDIA_BYTES) return
                knownFormat ?: return
            }
        }

        val finalCanonical = MediaSnifferFilter.canonicalizeUrl(resolvedUrl)
        if (finalCanonical in masterVariantCanonicalKeys) return

        val responseMime = MediaSnifferFilter.normalizeMime(probe.contentType) ?: hintMimeType
        val effectiveContext = contextHint?.takeIf { it.isNotBlank() } ?: getPageContextHint()
        val effectivePoster = posterHint?.takeIf { it.isNotBlank() } ?: getPagePoster()
        val title = MediaSnifferFilter.deriveTitle(resolvedUrl, getPageTitle())
        val sourceHost = MediaSnifferFilter.extractSourceHost(resolvedUrl)
        val sourceHint = MediaSnifferFilter.extractSourceHint(resolvedUrl, effectiveContext)

        if (finalFormat == CapturedMediaFormat.HLS) {
            when (val hls = hlsParser.parseHlsMaster(resolvedUrl, headers)) {
                is HlsParseResult.DrmProtected -> {
                    debugLog(resolvedUrl, responseMime, headers.referer, "HLS DRM korumalı")
                    onDrmBlocked(hls.reason)
                    return
                }
                is HlsParseResult.MasterPlaylist -> {
                    val childKeys = buildSet {
                        hls.variants.forEach { add(MediaSnifferFilter.canonicalizeUrl(it.streamUrl)) }
                        hls.childManifestUrls.forEach { add(MediaSnifferFilter.canonicalizeUrl(it)) }
                    }
                    masterVariantCanonicalKeys.addAll(childKeys)
                    capturedCanonicalKeys.add(finalCanonical)
                    val topEstimated = hls.variants.firstOrNull()?.estimatedSizeBytes ?: 0L
                    val detectedTag = MediaSnifferFilter.inferContentTag(
                        url = resolvedUrl,
                        contextText = effectiveContext,
                        audioTracks = hls.audioTracks,
                        subtitleTracks = hls.subtitleTracks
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
                        durationSeconds = hls.durationSeconds.takeIf { it > 0L } ?: durationHintSec,
                        headers = headers,
                        hlsVariants = hls.variants,
                        audioTracks = hls.audioTracks,
                        subtitleTracks = hls.subtitleTracks,
                        sourceHost = sourceHost,
                        sourceHint = sourceHint,
                        posterUrl = effectivePoster,
                        detectedTag = detectedTag
                    )
                    onMediaUpserted(item, hls.variants.firstOrNull()?.id, childKeys)
                    return
                }
                is HlsParseResult.MediaPlaylist -> {
                    if (finalCanonical in masterVariantCanonicalKeys) return
                    capturedCanonicalKeys.add(finalCanonical)
                    val detectedTag = MediaSnifferFilter.inferContentTag(
                        url = resolvedUrl,
                        contextText = effectiveContext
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
                        durationSeconds = hls.durationSeconds.takeIf { it > 0L } ?: durationHintSec,
                        headers = headers,
                        sourceHost = sourceHost,
                        sourceHint = sourceHint,
                        posterUrl = effectivePoster,
                        detectedTag = detectedTag
                    )
                    onMediaUpserted(item, null, emptySet())
                    return
                }
                HlsParseResult.Unavailable -> {
                    if (finalCanonical in masterVariantCanonicalKeys) return
                    capturedCanonicalKeys.add(finalCanonical)
                    val item = CapturedMediaItem(
                        id = finalCanonical,
                        url = resolvedUrl,
                        title = title,
                        format = CapturedMediaFormat.HLS,
                        mimeType = responseMime ?: "application/vnd.apple.mpegurl",
                        resolutionLabel = resolutionHint,
                        contentLengthBytes = -1L,
                        durationSeconds = durationHintSec,
                        headers = headers,
                        sourceHost = sourceHost,
                        sourceHint = sourceHint,
                        posterUrl = effectivePoster,
                        detectedTag = MediaSnifferFilter.inferContentTag(resolvedUrl, effectiveContext)
                    )
                    onMediaUpserted(item, null, emptySet())
                    return
                }
            }
        }

        if (finalFormat == CapturedMediaFormat.DASH) {
            when (val dash = hlsParser.parseDashManifest(resolvedUrl, headers)) {
                is HlsParseResult.DrmProtected -> {
                    onDrmBlocked(dash.reason)
                    return
                }
                is HlsParseResult.MasterPlaylist -> {
                    capturedCanonicalKeys.add(finalCanonical)
                    val topEstimated = dash.variants.firstOrNull()?.estimatedSizeBytes ?: 0L
                    val detectedTag = MediaSnifferFilter.inferContentTag(
                        url = resolvedUrl,
                        contextText = effectiveContext,
                        audioTracks = dash.audioTracks
                    )
                    val item = CapturedMediaItem(
                        id = finalCanonical,
                        url = resolvedUrl,
                        title = title,
                        format = CapturedMediaFormat.DASH,
                        mimeType = responseMime ?: "application/dash+xml",
                        resolutionLabel = dash.variants.firstOrNull()?.label ?: resolutionHint,
                        contentLengthBytes = if (topEstimated > 0L) topEstimated else -1L,
                        isEstimatedSize = topEstimated > 0L,
                        durationSeconds = dash.durationSeconds.takeIf { it > 0L } ?: durationHintSec,
                        headers = headers,
                        hlsVariants = dash.variants,
                        audioTracks = dash.audioTracks,
                        sourceHost = sourceHost,
                        sourceHint = sourceHint,
                        posterUrl = effectivePoster,
                        detectedTag = detectedTag
                    )
                    onMediaUpserted(item, dash.variants.firstOrNull()?.id, emptySet())
                    return
                }
                else -> Unit
            }
        }

        if (finalFormat.isDirectFile &&
            probe.contentLengthBytes in 1L until MediaSnifferFilter.MIN_MEDIA_BYTES
        ) {
            return
        }

        capturedCanonicalKeys.add(finalCanonical)
        val item = CapturedMediaItem(
            id = finalCanonical,
            url = resolvedUrl,
            title = title,
            format = finalFormat,
            mimeType = responseMime,
            resolutionLabel = resolutionHint,
            contentLengthBytes = probe.contentLengthBytes,
            durationSeconds = durationHintSec,
            headers = headers,
            sourceHost = sourceHost,
            sourceHint = sourceHint,
            posterUrl = effectivePoster,
            detectedTag = MediaSnifferFilter.inferContentTag(resolvedUrl, effectiveContext)
        )
        onMediaUpserted(item, null, emptySet())
    }

    private fun refreshExistingStreamToken(
        canonicalKey: String,
        freshUrl: String,
        format: CapturedMediaFormat,
        mimeType: String?,
        resolutionHint: String?,
        posterHint: String?,
        durationHintSec: Long,
        contextHint: String?,
        headers: HttpHeadersBundle
    ) {
        val effectiveContext = contextHint?.takeIf { it.isNotBlank() } ?: getPageContextHint()
        onMediaUpserted(
            CapturedMediaItem(
                id = canonicalKey,
                url = freshUrl,
                title = MediaSnifferFilter.deriveTitle(freshUrl, getPageTitle()),
                format = format,
                mimeType = mimeType,
                resolutionLabel = resolutionHint,
                durationSeconds = durationHintSec,
                headers = headers,
                sourceHost = MediaSnifferFilter.extractSourceHost(freshUrl),
                sourceHint = MediaSnifferFilter.extractSourceHint(freshUrl, effectiveContext),
                posterUrl = posterHint?.takeIf { it.isNotBlank() } ?: getPagePoster(),
                detectedTag = MediaSnifferFilter.inferContentTag(freshUrl, effectiveContext)
            ),
            null,
            emptySet()
        )
    }

    private fun headerIgnoreCase(headers: Map<String, String>, targetName: String): String? {
        headers[targetName]?.let { return it }
        return headers.entries.firstOrNull { it.key.equals(targetName, ignoreCase = true) }?.value
    }

    companion object {
        private const val TAG = "MediaSniffer"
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
