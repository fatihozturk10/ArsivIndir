package com.example.browser

import com.example.core.SystemChecks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

data class MediaProbeResult(
    val contentType: String? = null,
    val contentLengthBytes: Long = -1L,
    val acceptsRanges: Boolean = false,
    val finalUrl: String? = null,
    val httpCode: Int = 0,
    val bodyPeek: String? = null
)

data class HlsMediaPlaylistStats(
    val totalDurationSeconds: Long = 0L,
    val firstSegmentUrl: String? = null,
    val firstSegmentDurationSeconds: Double = 0.0,
    val isLiveStream: Boolean = false
)

sealed interface HlsParseResult {
    data class MasterPlaylist(
        val variants: List<HlsQualityVariant>,
        val durationSeconds: Long = 0L,
        val audioTracks: List<HlsAudioTrack> = emptyList(),
        val subtitleTracks: List<CapturedSubtitleTrack> = emptyList(),
        val childManifestUrls: Set<String> = emptySet()
    ) : HlsParseResult

    data class MediaPlaylist(
        val durationSeconds: Long = 0L,
        val estimatedSizeBytes: Long = 0L
    ) : HlsParseResult

    data class DrmProtected(val reason: String) : HlsParseResult
    data object Unavailable : HlsParseResult
}

class HlsPlaylistParser(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {

    suspend fun probeMedia(
        url: String,
        headers: HttpHeadersBundle = HttpHeadersBundle(),
        allowBodyPeekForDisguisedPlaylist: Boolean = false
    ): MediaProbeResult = withContext(Dispatchers.IO) {
        if (SystemChecks.extractValidUrl(url) == null) return@withContext MediaProbeResult()

        // Step 1: Lightweight HEAD request for Content-Type, Content-Length, and Accept-Ranges
        val headResult = runCatching {
            val req = buildRequest(url, headers).head().build()
            httpClient.newCall(req).execute().use { resp ->
                val contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val acceptRanges = resp.header("Accept-Ranges")
                    ?.equals("bytes", ignoreCase = true) == true
                MediaProbeResult(
                    contentType = resp.header("Content-Type"),
                    contentLengthBytes = contentLength,
                    acceptsRanges = acceptRanges,
                    finalUrl = resp.request.url.toString(),
                    httpCode = resp.code
                )
            }
        }.getOrNull()

        val headMime = MediaSnifferFilter.normalizeMime(headResult?.contentType)
        val isClearlyDirectVideo = headMime != null && headMime.startsWith("video/") && headMime != "video/mp2t"
        val isClearlyPlaylist = headMime == "application/vnd.apple.mpegurl" ||
            headMime == "application/x-mpegurl" ||
            headMime == "application/dash+xml"

        if (headResult != null && headResult.httpCode in 200..299 &&
            (isClearlyDirectVideo || isClearlyPlaylist) &&
            (headResult.contentLengthBytes > 0L || isClearlyPlaylist)
        ) {
            return@withContext headResult
        }

        // Step 2: Check whether a 512-byte Range peek is needed to detect disguised #EXTM3U / <MPD
        val needsPeek = allowBodyPeekForDisguisedPlaylist && (
            headResult == null ||
                headResult.httpCode !in 200..299 ||
                headMime == null ||
                headMime == "text/plain" ||
                headMime == "application/octet-stream" ||
                headMime == "binary/octet-stream" ||
                headMime.startsWith("image/") ||
                headMime.contains("xml")
            )

        if (!needsPeek && headResult != null && headResult.httpCode in 200..299) {
            return@withContext headResult
        }

        runCatching {
            val rangeEnd = if (allowBodyPeekForDisguisedPlaylist) PEEK_BYTES - 1 else 0
            val req = buildRequest(url, headers)
                .header("Range", "bytes=0-$rangeEnd")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val contentRange = resp.header("Content-Range")
                val parsedTotal = parseTotalFromContentRange(contentRange)
                    ?: resp.header("Content-Length")?.toLongOrNull()
                    ?: -1L
                val acceptsRanges = resp.code == 206 ||
                    resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                val respMime = resp.header("Content-Type")
                val normalizedRespMime = MediaSnifferFilter.normalizeMime(respMime)

                val peekText = if (allowBodyPeekForDisguisedPlaylist &&
                    resp.isSuccessful &&
                    (normalizedRespMime == null || !normalizedRespMime.startsWith("video/"))
                ) {
                    resp.body?.source()?.use { source ->
                        source.request(PEEK_BYTES)
                        val count = minOf(source.buffer.size, PEEK_BYTES)
                        if (count > 0L) source.buffer.clone().readUtf8(count) else null
                    }
                } else {
                    null
                }

                MediaProbeResult(
                    contentType = respMime ?: headResult?.contentType,
                    contentLengthBytes = if (parsedTotal > 0L) parsedTotal else (headResult?.contentLengthBytes ?: -1L),
                    acceptsRanges = acceptsRanges || (headResult?.acceptsRanges == true),
                    finalUrl = resp.request.url.toString(),
                    httpCode = resp.code,
                    bodyPeek = peekText
                )
            }
        }.getOrDefault(headResult ?: MediaProbeResult())
    }

    suspend fun parseHlsMaster(
        masterUrl: String,
        headers: HttpHeadersBundle = HttpHeadersBundle()
    ): HlsParseResult = withContext(Dispatchers.IO) {
        if (SystemChecks.extractValidUrl(masterUrl) == null) return@withContext HlsParseResult.Unavailable

        val fetched = fetchManifestText(masterUrl, headers) ?: return@withContext HlsParseResult.Unavailable
        val (resolvedBase, text) = fetched

        when (val parsed = parseMasterPlaylistContent(resolvedBase, text)) {
            is HlsParseResult.MasterPlaylist -> {
                val sampleVariant = parsed.variants.lastOrNull() ?: parsed.variants.firstOrNull()
                val sampleStats = if (sampleVariant != null) {
                    val sampleText = fetchManifestText(sampleVariant.streamUrl, headers)
                    if (sampleText != null) {
                        if (MediaSnifferFilter.containsDrmMarkersInManifest(sampleText.second)) {
                            return@withContext HlsParseResult.DrmProtected(MediaSnifferFilter.DRM_WARNING_MESSAGE)
                        }
                        parseMediaPlaylistStats(sampleText.first, sampleText.second)
                    } else {
                        HlsMediaPlaylistStats()
                    }
                } else {
                    HlsMediaPlaylistStats()
                }

                val duration = sampleStats.totalDurationSeconds
                val enrichedVariants = parsed.variants.map { variant ->
                    val estBytes = estimateHlsBytes(variant.bandwidthBps, duration)
                    variant.copy(
                        estimatedSizeBytes = estBytes,
                        durationSeconds = duration
                    )
                }
                parsed.copy(
                    variants = enrichedVariants,
                    durationSeconds = duration
                )
            }

            is HlsParseResult.MediaPlaylist -> {
                val stats = parseMediaPlaylistStats(resolvedBase, text)
                val estBytes = estimateMediaPlaylistSize(stats, headers)
                HlsParseResult.MediaPlaylist(
                    durationSeconds = stats.totalDurationSeconds,
                    estimatedSizeBytes = estBytes
                )
            }

            else -> parsed
        }
    }

    suspend fun parseDashManifest(
        mpdUrl: String,
        headers: HttpHeadersBundle = HttpHeadersBundle()
    ): HlsParseResult = withContext(Dispatchers.IO) {
        if (SystemChecks.extractValidUrl(mpdUrl) == null) return@withContext HlsParseResult.Unavailable
        val fetched = fetchManifestText(mpdUrl, headers) ?: return@withContext HlsParseResult.Unavailable
        parseDashManifestContent(fetched.first, fetched.second)
    }

    private fun fetchManifestText(
        url: String,
        headers: HttpHeadersBundle
    ): Pair<String, String>? {
        return runCatching {
            val req = buildRequest(url, headers).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body ?: return@use null
                val text = body.source().use { source ->
                    source.request(MAX_MANIFEST_BYTES)
                    source.buffer.clone().readUtf8(minOf(source.buffer.size, MAX_MANIFEST_BYTES))
                }
                resp.request.url.toString() to text
            }
        }.getOrNull()
    }

    private fun estimateMediaPlaylistSize(
        stats: HlsMediaPlaylistStats,
        headers: HttpHeadersBundle
    ): Long {
        if (stats.totalDurationSeconds <= 0L ||
            stats.firstSegmentUrl.isNullOrBlank() ||
            stats.firstSegmentDurationSeconds <= 0.0
        ) {
            return 0L
        }
        val segBytes = runCatching {
            val req = buildRequest(stats.firstSegmentUrl, headers).head().build()
            httpClient.newCall(req).execute().use { resp ->
                resp.header("Content-Length")?.toLongOrNull() ?: -1L
            }
        }.getOrDefault(-1L)

        if (segBytes <= 0L) return 0L
        val bytesPerSecond = segBytes.toDouble() / stats.firstSegmentDurationSeconds
        return (bytesPerSecond * stats.totalDurationSeconds.toDouble()).roundToLong().coerceAtLeast(0L)
    }

    private fun buildRequest(url: String, headers: HttpHeadersBundle): Request.Builder {
        return Request.Builder().url(url).apply {
            SystemChecks.sanitizeHeaderValue(headers.userAgent)?.let { header("User-Agent", it) }
            SystemChecks.sanitizeHeaderValue(headers.referer)?.let { header("Referer", it) }
            SystemChecks.sanitizeHeaderValue(headers.origin)?.let { header("Origin", it) }
            SystemChecks.sanitizeHeaderValue(headers.cookie)?.let { header("Cookie", it) }
        }
    }

    companion object {
        private const val PEEK_BYTES = 512L
        private const val MAX_MANIFEST_BYTES = 512L * 1024L
        private val bandwidthRegex = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
        private val averageBandwidthRegex = Regex("""AVERAGE-BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
        private val resolutionRegex = Regex("""RESOLUTION=(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
        private val nameRegex = Regex("""NAME="([^"]+)"""", RegexOption.IGNORE_CASE)
        private val typeRegex = Regex("""TYPE=([A-Z-]+)""", RegexOption.IGNORE_CASE)
        private val groupIdRegex = Regex("""GROUP-ID="([^"]+)"""", RegexOption.IGNORE_CASE)
        private val audioGroupRefRegex = Regex("""AUDIO="([^"]+)"""", RegexOption.IGNORE_CASE)
        private val languageRegex = Regex("""LANGUAGE="([^"]+)"""", RegexOption.IGNORE_CASE)
        private val uriAttrRegex = Regex("""URI="([^"]+)"""", RegexOption.IGNORE_CASE)
        private val defaultYesRegex = Regex("""DEFAULT=YES""", RegexOption.IGNORE_CASE)
        private val extInfRegex = Regex("""#EXTINF:([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
        private val isoDurationRegex = Regex("""mediaPresentationDuration="PT(?:(\d+)H)?(?:(\d+)M)?(?:([0-9.]+)S)?"""", RegexOption.IGNORE_CASE)
        private val dashRepresentationRegex = Regex("""<Representation\b([^>]*)>""", RegexOption.IGNORE_CASE)
        private val dashAdaptationRegex = Regex("""<AdaptationSet\b([^>]*)>""", RegexOption.IGNORE_CASE)
        private val xmlAttrHeight = Regex("""height="(\d+)"""", RegexOption.IGNORE_CASE)
        private val xmlAttrBandwidth = Regex("""bandwidth="(\d+)"""", RegexOption.IGNORE_CASE)
        private val xmlAttrLang = Regex("""lang="([^"]+)"""", RegexOption.IGNORE_CASE)
        private val xmlAttrContentType = Regex("""contentType="([^"]+)"""", RegexOption.IGNORE_CASE)
        private val xmlAttrMimeType = Regex("""mimeType="([^"]+)"""", RegexOption.IGNORE_CASE)

        fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        fun parseTotalFromContentRange(header: String?): Long? {
            if (header.isNullOrBlank()) return null
            val totalPart = header.substringAfterLast('/', missingDelimiterValue = "").trim()
            return totalPart.toLongOrNull()?.takeIf { it > 0L }
        }

        fun estimateHlsBytes(bandwidthBps: Long, durationSeconds: Long): Long {
            if (bandwidthBps <= 0L || durationSeconds <= 0L) return 0L
            return ((bandwidthBps.toDouble() / 8.0) * durationSeconds.toDouble())
                .roundToLong()
                .coerceAtLeast(0L)
        }

        fun parseMediaPlaylistStats(baseUrl: String, content: String): HlsMediaPlaylistStats {
            if (content.isBlank() || !content.contains("#EXTM3U", ignoreCase = true)) {
                return HlsMediaPlaylistStats()
            }
            val lines = content.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()

            var totalSeconds = 0.0
            var firstSegUrl: String? = null
            var firstSegDuration = 0.0
            var hasEndList = false
            var index = 0

            while (index < lines.size) {
                val line = lines[index]
                if (line.equals("#EXT-X-ENDLIST", ignoreCase = true)) {
                    hasEndList = true
                }
                val match = extInfRegex.find(line)
                if (match != null) {
                    val segDuration = match.groupValues.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                    if (segDuration > 0.0) {
                        totalSeconds += segDuration
                        if (firstSegUrl == null) {
                            var uriIdx = index + 1
                            while (uriIdx < lines.size && lines[uriIdx].startsWith("#")) {
                                uriIdx++
                            }
                            if (uriIdx < lines.size) {
                                firstSegUrl = resolveRelativeUrl(baseUrl, lines[uriIdx])
                                firstSegDuration = segDuration
                            }
                        }
                    }
                }
                index++
            }

            val roundedDuration = totalSeconds.roundToLong().coerceAtLeast(0L)
            return HlsMediaPlaylistStats(
                totalDurationSeconds = roundedDuration,
                firstSegmentUrl = firstSegUrl,
                firstSegmentDurationSeconds = firstSegDuration,
                isLiveStream = !hasEndList && roundedDuration < 60L
            )
        }

        fun parseMasterPlaylistContent(
            masterUrl: String,
            content: String
        ): HlsParseResult {
            if (content.isBlank() || !content.contains("#EXTM3U", ignoreCase = true)) {
                return HlsParseResult.Unavailable
            }

            if (MediaSnifferFilter.containsDrmMarkersInManifest(content)) {
                return HlsParseResult.DrmProtected(MediaSnifferFilter.DRM_WARNING_MESSAGE)
            }

            if (!content.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
                val stats = parseMediaPlaylistStats(masterUrl, content)
                return HlsParseResult.MediaPlaylist(durationSeconds = stats.totalDurationSeconds)
            }

            val lines = content.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList()

            val variants = mutableListOf<HlsQualityVariant>()
            val audioTracks = mutableListOf<HlsAudioTrack>()
            val subtitleTracks = mutableListOf<CapturedSubtitleTrack>()
            val childUrls = LinkedHashSet<String>()

            var index = 0
            while (index < lines.size) {
                val line = lines[index]
                if (line.startsWith("#EXT-X-MEDIA:", ignoreCase = true)) {
                    val mediaType = typeRegex.find(line)?.groupValues?.getOrNull(1)?.uppercase(Locale.ROOT)
                    val groupId = groupIdRegex.find(line)?.groupValues?.getOrNull(1).orEmpty()
                    val name = nameRegex.find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    val lang = languageRegex.find(line)?.groupValues?.getOrNull(1)?.trim()?.lowercase(Locale.ROOT)
                    val rawUri = uriAttrRegex.find(line)?.groupValues?.getOrNull(1)
                    val resolvedUri = rawUri?.let { resolveRelativeUrl(masterUrl, it) }
                    if (resolvedUri != null) {
                        childUrls.add(resolvedUri)
                    }

                    when (mediaType) {
                        "AUDIO" -> {
                            val label = formatAudioTrackLabel(name, lang)
                            val trackId = "audio_${groupId}_${lang.orEmpty()}_${audioTracks.size}"
                            audioTracks.add(
                                HlsAudioTrack(
                                    id = trackId,
                                    label = label,
                                    language = lang,
                                    groupId = groupId,
                                    streamUrl = resolvedUri,
                                    isDefault = defaultYesRegex.containsMatchIn(line)
                                )
                            )
                        }
                        "SUBTITLES" -> {
                            if (resolvedUri != null && SystemChecks.extractValidUrl(resolvedUri) != null) {
                                val label = formatSubtitleTrackLabel(name, lang)
                                subtitleTracks.add(
                                    CapturedSubtitleTrack(
                                        id = MediaSnifferFilter.canonicalizeUrl(resolvedUri),
                                        label = "$label • HLS",
                                        language = lang,
                                        url = resolvedUri,
                                        format = "vtt"
                                    )
                                )
                            }
                        }
                    }
                    index++
                    continue
                }

                if (line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true)) {
                    val avgBandwidth = averageBandwidthRegex.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    val peakBandwidth = bandwidthRegex.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    val effectiveBandwidth = avgBandwidth?.takeIf { it > 0L } ?: peakBandwidth
                    val resMatch = resolutionRegex.find(line)
                    val height = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                    val explicitName = nameRegex.find(line)?.groupValues?.getOrNull(1)
                    val audioGroupRef = audioGroupRefRegex.find(line)?.groupValues?.getOrNull(1)

                    var uriLineIndex = index + 1
                    while (uriLineIndex < lines.size && lines[uriLineIndex].startsWith("#")) {
                        uriLineIndex++
                    }

                    if (uriLineIndex < lines.size) {
                        val rawVariantUri = lines[uriLineIndex]
                        val resolvedUrl = resolveRelativeUrl(masterUrl, rawVariantUri)
                        if (resolvedUrl != null && SystemChecks.extractValidUrl(resolvedUrl) != null) {
                            childUrls.add(resolvedUrl)
                            val normalizedHeight = normalizeBucket(height)
                            val label = when {
                                normalizedHeight > 0 -> "${normalizedHeight}p"
                                !explicitName.isNullOrBlank() -> explicitName
                                effectiveBandwidth > 0L -> "${(effectiveBandwidth / 1000L)} kbps"
                                else -> "Akış ${variants.size + 1}"
                            }
                            variants.add(
                                HlsQualityVariant(
                                    id = "hls_${normalizedHeight}_${effectiveBandwidth}",
                                    label = label,
                                    height = normalizedHeight,
                                    bandwidthBps = effectiveBandwidth,
                                    streamUrl = resolvedUrl,
                                    audioGroupId = audioGroupRef
                                )
                            )
                        }
                        index = uriLineIndex + 1
                        continue
                    }
                }
                index++
            }

            val deduplicatedVariants = variants
                .groupBy { if (it.height > 0) "h_${it.height}" else MediaSnifferFilter.canonicalizeUrl(it.streamUrl) }
                .values
                .map { group -> group.maxBy { it.bandwidthBps } }
                .sortedWith(
                    compareByDescending<HlsQualityVariant> { it.height }
                        .thenByDescending { it.bandwidthBps }
                )

            val deduplicatedAudio = audioTracks
                .distinctBy { "${it.label.lowercase(Locale.ROOT)}|${it.language.orEmpty()}" }
            val deduplicatedSubtitles = subtitleTracks.distinctBy { it.id }

            return if (deduplicatedVariants.isNotEmpty()) {
                HlsParseResult.MasterPlaylist(
                    variants = deduplicatedVariants,
                    audioTracks = deduplicatedAudio,
                    subtitleTracks = deduplicatedSubtitles,
                    childManifestUrls = childUrls
                )
            } else {
                val stats = parseMediaPlaylistStats(masterUrl, content)
                HlsParseResult.MediaPlaylist(durationSeconds = stats.totalDurationSeconds)
            }
        }

        fun parseDashManifestContent(
            mpdUrl: String,
            content: String
        ): HlsParseResult {
            if (content.isBlank() || !content.contains("<MPD", ignoreCase = true)) {
                return HlsParseResult.Unavailable
            }
            if (MediaSnifferFilter.containsDrmMarkersInManifest(content)) {
                return HlsParseResult.DrmProtected(MediaSnifferFilter.DRM_WARNING_MESSAGE)
            }

            val durationSec = parseIsoDurationSeconds(content)
            val variants = mutableListOf<HlsQualityVariant>()
            dashRepresentationRegex.findAll(content).forEach { match ->
                val attrs = match.groupValues[1]
                val rawHeight = xmlAttrHeight.find(attrs)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val bandwidth = xmlAttrBandwidth.find(attrs)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                val mime = xmlAttrMimeType.find(attrs)?.groupValues?.getOrNull(1).orEmpty()
                if (rawHeight > 0 && !mime.startsWith("audio/", ignoreCase = true)) {
                    val normalizedHeight = normalizeBucket(rawHeight)
                    variants.add(
                        HlsQualityVariant(
                            id = "dash_${normalizedHeight}_$bandwidth",
                            label = "${normalizedHeight}p",
                            height = normalizedHeight,
                            bandwidthBps = bandwidth,
                            streamUrl = mpdUrl,
                            estimatedSizeBytes = estimateHlsBytes(bandwidth, durationSec),
                            durationSeconds = durationSec
                        )
                    )
                }
            }

            val audioTracks = mutableListOf<HlsAudioTrack>()
            dashAdaptationRegex.findAll(content).forEach { match ->
                val attrs = match.groupValues[1]
                val cType = xmlAttrContentType.find(attrs)?.groupValues?.getOrNull(1).orEmpty()
                val mime = xmlAttrMimeType.find(attrs)?.groupValues?.getOrNull(1).orEmpty()
                if (cType.equals("audio", ignoreCase = true) || mime.startsWith("audio/", ignoreCase = true)) {
                    val lang = xmlAttrLang.find(attrs)?.groupValues?.getOrNull(1)?.trim()?.lowercase(Locale.ROOT)
                    if (!lang.isNullOrBlank()) {
                        audioTracks.add(
                            HlsAudioTrack(
                                id = "dash_audio_${lang}_${audioTracks.size}",
                                label = formatAudioTrackLabel("", lang),
                                language = lang,
                                isDefault = audioTracks.isEmpty()
                            )
                        )
                    }
                }
            }

            val dedupVariants = variants
                .groupBy { it.height }
                .values
                .map { group -> group.maxBy { it.bandwidthBps } }
                .sortedByDescending { it.height }

            val dedupAudio = audioTracks.distinctBy { it.language.orEmpty() }

            return if (dedupVariants.isNotEmpty()) {
                HlsParseResult.MasterPlaylist(
                    variants = dedupVariants,
                    durationSeconds = durationSec,
                    audioTracks = dedupAudio
                )
            } else {
                HlsParseResult.MediaPlaylist(durationSeconds = durationSec)
            }
        }

        private fun parseIsoDurationSeconds(xml: String): Long {
            val match = isoDurationRegex.find(xml) ?: return 0L
            val h = match.groupValues.getOrNull(1)?.toLongOrNull() ?: 0L
            val m = match.groupValues.getOrNull(2)?.toLongOrNull() ?: 0L
            val s = match.groupValues.getOrNull(3)?.toDoubleOrNull()?.roundToLong() ?: 0L
            return (h * 3600L + m * 60L + s).coerceAtLeast(0L)
        }

        private fun formatAudioTrackLabel(rawName: String, lang: String?): String {
            val cleanName = rawName.trim()
            val normalizedLang = lang?.lowercase(Locale.ROOT)?.substringBefore('-')
            return when {
                normalizedLang == "tr" || cleanName.contains("türk", ignoreCase = true) ||
                    cleanName.contains("turk", ignoreCase = true) -> {
                    if (cleanName.contains("dublaj", ignoreCase = true)) cleanName else "Türkçe (Dublaj)"
                }
                normalizedLang == "en" || cleanName.equals("english", ignoreCase = true) -> "İngilizce (Orijinal)"
                cleanName.isNotBlank() -> cleanName
                normalizedLang == "de" -> "Almanca"
                normalizedLang == "fr" -> "Fransızca"
                normalizedLang == "es" -> "İspanyolca"
                normalizedLang == "ja" -> "Japonca"
                normalizedLang == "ko" -> "Korece"
                !lang.isNullOrBlank() -> lang.uppercase(Locale.ROOT)
                else -> "Varsayılan Ses"
            }
        }

        private fun formatSubtitleTrackLabel(rawName: String, lang: String?): String {
            val cleanName = rawName.trim()
            val normalizedLang = lang?.lowercase(Locale.ROOT)?.substringBefore('-')
            return when {
                normalizedLang == "tr" || cleanName.contains("türk", ignoreCase = true) ||
                    cleanName.contains("turk", ignoreCase = true) -> "Türkçe Altyazı"
                normalizedLang == "en" || cleanName.equals("english", ignoreCase = true) -> "İngilizce Altyazı"
                cleanName.isNotBlank() -> cleanName
                !lang.isNullOrBlank() -> "${lang.uppercase(Locale.ROOT)} Altyazı"
                else -> "Altyazı"
            }
        }

        fun resolveRelativeUrl(baseUrl: String, relativeOrAbsolute: String): String? {
            val trimmed = relativeOrAbsolute.trim()
            if (trimmed.isEmpty()) return null
            return runCatching {
                val base = URI(baseUrl)
                base.resolve(trimmed).toString()
            }.getOrNull()
        }

        private fun normalizeBucket(rawHeight: Int): Int {
            return when {
                rawHeight <= 0 -> 0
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
}
