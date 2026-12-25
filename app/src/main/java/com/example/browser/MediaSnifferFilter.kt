package com.example.browser

import com.example.core.SystemChecks
import java.net.URI
import java.util.Locale

sealed interface SniffDecision {
    data object Ignored : SniffDecision
    data class BlockedDrm(val url: String, val reason: String) : SniffDecision
    data class Captured(
        val canonicalKey: String,
        val format: CapturedMediaFormat,
        val mimeType: String?
    ) : SniffDecision
}

object MediaSnifferFilter {

    const val MIN_MEDIA_BYTES: Long = 100L * 1024L // 100 KB minimum for direct video files
    const val DRM_WARNING_MESSAGE = "Bu medya korumalı olduğu için indirilemez"

    private val definitelyStaticExtensions = setOf(
        "css", "js", "mjs", "map", "woff", "woff2", "ttf", "otf", "eot",
        "svg", "ico", "cur", "pdf", "zip", "gz", "wasm"
    )

    private val segmentExtensions = setOf(
        "ts", "m4s", "m4f", "m4a", "cmfv", "cmfa", "aac", "vtt", "srt", "ass"
    )

    private val disguisedMediaExtensions = setOf(
        "txt", "jpg", "jpeg", "png", "webp", "gif", "bin", "dat", "php", "json", "html", "htm"
    )

    private val adHostKeywords = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "imasdk.googleapis.com",
        "adsystem.com",
        "adservice.google",
        "adnxs.com",
        "taboola.com",
        "outbrain.com",
        "rubiconproject.com",
        "pubmatic.com",
        "criteo.com",
        "moatads.com",
        "scorecardresearch.com",
        "exoclick.com",
        "popads.net",
        "propellerads.com",
        "trafficjunky.net",
        "juicyads.com",
        "google-analytics.com",
        "googletagmanager.com",
        "facebook.net"
    )

    private val adPathKeywords = listOf(
        "/ads/",
        "/adserver",
        "/preroll",
        "/midroll",
        "/postroll",
        "/vast",
        "/vmap",
        "/pagead/",
        "ad_break",
        "adunit",
        "sponsored_video",
        "/beacon",
        "/telemetry",
        "/analytics"
    )

    private val segmentPathHints = listOf(
        "/seg-",
        "/seg_",
        "/chunk-",
        "/chunk_",
        "/frag-",
        "segment_",
        "segment-",
        "_init.mp4",
        "init.mp4",
        "/init-",
        "part_"
    )

    private val mediaProbePathHints = listOf(
        "m3u8", "hls", "dash", "mpd", "master", "playlist", "manifest",
        "stream", "video", "media", "vod", "play", "chunklist", "index",
        "embed", "cdn", "get_file", "file2", "secvideo"
    )

    private val drmUrlKeywords = listOf(
        "widevine",
        "fairplay",
        "playready",
        "clearkey",
        "drmlicense",
        "drm-license",
        "/license?",
        "/drm/",
        ".wvm",
        "skd://"
    )

    /**
     * Ephemeral auth/token/tracking query keys stripped ONLY for deduplication keys.
     * The original full URL (with the live token) is always preserved for downloading.
     */
    private val ephemeralQueryKeys = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "fbclid", "gclid", "cb", "rnd", "rand", "_",
        "token", "t", "ts", "timestamp", "sig", "signature", "sign",
        "expires", "expire", "exp", "e", "h", "hash", "md5", "auth",
        "st", "key", "hdnts", "hdnea", "nonce", "session", "sid", "s"
    )

    fun classifyCandidate(
        rawUrl: String?,
        contentType: String? = null,
        contentLength: Long? = null,
        bodyPeek: String? = null
    ): SniffDecision {
        val url = rawUrl?.trim().orEmpty()
        if (url.isEmpty()) return SniffDecision.Ignored

        val lowerUrl = url.lowercase(Locale.ROOT)

        // 1. Filter out blob: / mediasource: URLs silently so real underlying .m3u8/.mpd requests are captured instead
        if (lowerUrl.startsWith("blob:") || lowerUrl.startsWith("mediasource:")) {
            return SniffDecision.Ignored
        }

        // 2. Detect explicit DRM license endpoints
        if (drmUrlKeywords.any { lowerUrl.contains(it) }) {
            return SniffDecision.BlockedDrm(url = url, reason = DRM_WARNING_MESSAGE)
        }

        // 3. Enforce strict http/https scheme
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) {
            return SniffDecision.Ignored
        }

        val uri = runCatching { URI(url) }.getOrNull() ?: return SniffDecision.Ignored
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val path = uri.path?.lowercase(Locale.ROOT).orEmpty()

        // 4. Reject ad / tracker hosts and paths
        if (adHostKeywords.any { host == it || host.endsWith(".$it") }) {
            return SniffDecision.Ignored
        }
        if (adPathKeywords.any { lowerUrl.contains(it) }) {
            return SniffDecision.Ignored
        }

        val normalizedMime = normalizeMime(contentType)
        if (normalizedMime != null && (
                normalizedMime.contains("playready") ||
                    normalizedMime.contains("widevine") ||
                    normalizedMime.contains("drm")
                )
        ) {
            return SniffDecision.BlockedDrm(url = url, reason = DRM_WARNING_MESSAGE)
        }

        // 5. Inspect peeked manifest body first (handles disguised .txt / .jpg / extensionless playlists)
        if (!bodyPeek.isNullOrBlank()) {
            if (containsDrmMarkersInManifest(bodyPeek)) {
                return SniffDecision.BlockedDrm(url = url, reason = DRM_WARNING_MESSAGE)
            }
            val bodyFormat = detectFormatFromContentPeek(bodyPeek)
            if (bodyFormat != null) {
                return SniffDecision.Captured(
                    canonicalKey = canonicalizeUrl(url),
                    format = bodyFormat,
                    mimeType = normalizedMime ?: when (bodyFormat) {
                        CapturedMediaFormat.HLS -> "application/vnd.apple.mpegurl"
                        CapturedMediaFormat.DASH -> "application/dash+xml"
                        else -> null
                    }
                )
            }
        }

        val extension = extractPathExtension(path)

        // 6. Never list individual HLS/DASH segment chunks (.ts, .m4s, init.mp4, etc.)
        if (extension != null && extension in segmentExtensions) {
            return SniffDecision.Ignored
        }
        if (normalizedMime == "video/mp2t") {
            return SniffDecision.Ignored
        }
        if (segmentPathHints.any { path.contains(it) }) {
            return SniffDecision.Ignored
        }

        // 7. Determine format via Response Content-Type first (handles extensionless & disguised URLs), then extension
        val detectedFormat = detectFormatByMime(normalizedMime)
            ?: detectFormatByUrl(extension, lowerUrl)
            ?: return SniffDecision.Ignored

        // 8. Enforce 100 KB minimum size filter for direct video files (playlists .m3u8/.mpd are small text files)
        if (detectedFormat.isDirectFile && contentLength != null && contentLength in 1L until MIN_MEDIA_BYTES) {
            return SniffDecision.Ignored
        }

        return SniffDecision.Captured(
            canonicalKey = canonicalizeUrl(url),
            format = detectedFormat,
            mimeType = normalizedMime
        )
    }

    /**
     * Decides whether an intercepted network request whose URL does not explicitly end in .mp4/.m3u8
     * should undergo a lightweight background HEAD / 512-byte peek probe for Content-Type & #EXTM3U.
     */
    fun shouldProbeForDisguisedMedia(
        rawUrl: String?,
        requestAcceptHeader: String? = null
    ): Boolean {
        val url = rawUrl?.trim().orEmpty()
        val lowerUrl = url.lowercase(Locale.ROOT)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return false

        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        val path = uri.path?.lowercase(Locale.ROOT).orEmpty()
        if (host.isBlank() || path.isBlank() || path == "/") return false

        if (adHostKeywords.any { host == it || host.endsWith(".$it") }) return false
        if (adPathKeywords.any { lowerUrl.contains(it) }) return false
        if (segmentPathHints.any { path.contains(it) }) return false

        val ext = extractPathExtension(path)
        if (ext != null && (ext in definitelyStaticExtensions || ext in segmentExtensions)) {
            return false
        }

        val acceptLower = requestAcceptHeader?.lowercase(Locale.ROOT).orEmpty()
        // Real <img>, <link rel="stylesheet">, or full HTML document navigations should not be probed
        if (acceptLower.startsWith("image/") ||
            acceptLower.startsWith("text/css") ||
            acceptLower.startsWith("text/html")
        ) {
            return false
        }

        // Already a known media URL -> definitely probe for Content-Length / Master Playlist
        if (classifyCandidate(url) is SniffDecision.Captured) return true

        val hasMediaHint = mediaProbePathHints.any { lowerUrl.contains(it) }
        val isXhrOrMediaFetch = acceptLower.isBlank() ||
            acceptLower.contains("*/*") ||
            acceptLower.contains("video/") ||
            acceptLower.contains("mpegurl") ||
            acceptLower.contains("dash+xml") ||
            acceptLower.contains("octet-stream")

        return when {
            ext == null && (hasMediaHint || isXhrOrMediaFetch) -> true
            ext in disguisedMediaExtensions && hasMediaHint && isXhrOrMediaFetch -> true
            else -> false
        }
    }

    fun detectFormatFromContentPeek(bodyPeek: String): CapturedMediaFormat? {
        val trimmed = bodyPeek.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (trimmed.isEmpty()) return null
        val firstLine = trimmed.lineSequence().firstOrNull()?.trim().orEmpty()
        if (firstLine.startsWith("#EXTM3U", ignoreCase = true)) {
            return CapturedMediaFormat.HLS
        }
        val headUpper = trimmed.take(256).uppercase(Locale.ROOT)
        if (headUpper.contains("<MPD") && headUpper.contains("MPEG:DASH")) {
            return CapturedMediaFormat.DASH
        }
        if (headUpper.startsWith("<MPD") || headUpper.contains("<MPD ")) {
            return CapturedMediaFormat.DASH
        }
        return null
    }

    private fun detectFormatByMime(mime: String?): CapturedMediaFormat? {
        if (mime.isNullOrBlank()) return null
        return when {
            mime == "application/vnd.apple.mpegurl" ||
                mime == "application/x-mpegurl" ||
                mime == "audio/mpegurl" ||
                mime == "audio/x-mpegurl" ||
                mime == "vnd.apple.mpegurl" -> CapturedMediaFormat.HLS

            mime == "application/dash+xml" -> CapturedMediaFormat.DASH
            mime == "video/mp4" -> CapturedMediaFormat.MP4
            mime == "video/webm" -> CapturedMediaFormat.WEBM
            mime == "video/quicktime" -> CapturedMediaFormat.MOV
            mime.startsWith("video/") && mime != "video/mp2t" -> CapturedMediaFormat.VIDEO
            else -> null
        }
    }

    private fun detectFormatByUrl(extension: String?, lowerUrl: String): CapturedMediaFormat? {
        when (extension) {
            "m3u8" -> return CapturedMediaFormat.HLS
            "mpd" -> return CapturedMediaFormat.DASH
            "mp4", "m4v" -> return CapturedMediaFormat.MP4
            "webm" -> return CapturedMediaFormat.WEBM
            "mov" -> return CapturedMediaFormat.MOV
        }
        if (extension == null || extension !in definitelyStaticExtensions) {
            if (lowerUrl.contains(".m3u8")) return CapturedMediaFormat.HLS
            if (lowerUrl.contains(".mpd")) return CapturedMediaFormat.DASH
        }
        return null
    }

    fun containsDrmMarkersInManifest(manifestText: String): Boolean {
        val upper = manifestText.uppercase(Locale.ROOT)
        if (upper.contains("SAMPLE-AES") ||
            upper.contains("EDEF8BA9-79D6-4ACE-A3C8-27DCD51D21ED") || // Widevine UUID
            upper.contains("COM.APPLE.STREAMINGKEYDELIVERY") || // FairPlay
            upper.contains("9A04F079-9840-4286-AB92-E65BE0885F95") || // PlayReady UUID
            upper.contains("SKD://")
        ) {
            return true
        }
        // Check #EXT-X-KEY with unsupported encryption schemes (non-NONE and non-plain AES-128)
        manifestText.lineSequence().forEach { line ->
            val trimmed = line.trim().uppercase(Locale.ROOT)
            if (trimmed.startsWith("#EXT-X-KEY:")) {
                val hasUnsupportedMethod = trimmed.contains("METHOD=SAMPLE-AES") ||
                    trimmed.contains("KEYFORMAT=\"URN:UUID:") ||
                    trimmed.contains("KEYFORMAT=\"COM.APPLE.")
                if (hasUnsupportedMethod) return true
            }
        }
        if (upper.contains("<CONTENTPROTECTION") &&
            (upper.contains("WIDEVINE") ||
                upper.contains("PLAYREADY") ||
                upper.contains("EDEF8BA9") ||
                upper.contains("CENC"))
        ) {
            return true
        }
        return false
    }

    /**
     * Generates a token-agnostic canonical key so streams whose query token rotates
     * are deduplicated to a single list entry.
     */
    fun canonicalizeUrl(url: String): String {
        return try {
            val uri = URI(url)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: "https"
            val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
            val port = if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            val path = uri.rawPath.orEmpty()
            val stableQuery = uri.rawQuery
                ?.split('&')
                ?.filter { pair ->
                    val key = pair.substringBefore('=').lowercase(Locale.ROOT)
                    key.isNotBlank() && key !in ephemeralQueryKeys
                }
                ?.sorted()
                ?.joinToString("&")
                ?.takeIf { it.isNotBlank() }

            buildString {
                append(scheme).append("://").append(host).append(port).append(path)
                if (stableQuery != null) {
                    append('?').append(stableQuery)
                }
            }
        } catch (_: Exception) {
            url.substringBefore('#').trim()
        }
    }

    fun deriveTitle(url: String, pageTitle: String?): String {
        val cleanedPage = pageTitle?.trim()?.takeIf { it.length >= 2 && !it.startsWith("http", ignoreCase = true) }
        if (cleanedPage != null) {
            return SystemChecks.sanitizeFileName(cleanedPage)
        }
        val pathSegment = runCatching {
            URI(url).path?.substringAfterLast('/')?.substringBeforeLast('.')
        }.getOrNull().orEmpty()
        return if (pathSegment.length >= 2 &&
            !pathSegment.equals("master", ignoreCase = true) &&
            !pathSegment.equals("index", ignoreCase = true) &&
            !pathSegment.equals("playlist", ignoreCase = true) &&
            !pathSegment.equals("manifest", ignoreCase = true)
        ) {
            SystemChecks.sanitizeFileName(pathSegment)
        } else {
            val host = runCatching { URI(url).host.orEmpty() }.getOrDefault("")
                .removePrefix("www.")
            if (host.isNotBlank()) SystemChecks.sanitizeFileName("$host Video") else "Yakalanan Video"
        }
    }

    fun normalizeMime(contentType: String?): String? {
        return contentType
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() }
    }

    private fun extractPathExtension(path: String): String? {
        val lastSegment = path.substringAfterLast('/')
        val dotIndex = lastSegment.lastIndexOf('.')
        if (dotIndex <= 0 || dotIndex >= lastSegment.lastIndex) return null
        return lastSegment.substring(dotIndex + 1).lowercase(Locale.ROOT)
    }
}
