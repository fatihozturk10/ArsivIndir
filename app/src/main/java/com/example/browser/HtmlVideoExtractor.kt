package com.example.browser

import com.example.core.SystemChecks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

data class ExtractedHtmlMedia(
    val title: String?,
    val thumbnailUrl: String?,
    val mediaUrls: List<String>,
    val drmDetected: Boolean
)

class HtmlVideoExtractor(
    private val httpClient: OkHttpClient = HlsPlaylistParser.defaultHttpClient()
) {

    suspend fun fetchAndExtract(
        pageUrl: String,
        headers: HttpHeadersBundle = HttpHeadersBundle()
    ): ExtractedHtmlMedia? = withContext(Dispatchers.IO) {
        if (SystemChecks.extractValidUrl(pageUrl) == null) return@withContext null
        runCatching {
            val req = Request.Builder()
                .url(pageUrl)
                .apply {
                    val ua = SystemChecks.sanitizeHeaderValue(headers.userAgent) ?: DEFAULT_MOBILE_UA
                    header("User-Agent", ua)
                    SystemChecks.sanitizeHeaderValue(headers.referer)?.let { header("Referer", it) }
                    SystemChecks.sanitizeHeaderValue(headers.cookie)?.let { header("Cookie", it) }
                }
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val contentType = resp.header("Content-Type").orEmpty()
                if (!contentType.contains("text/html", ignoreCase = true) &&
                    !contentType.contains("application/xhtml", ignoreCase = true)
                ) {
                    return@use null
                }
                val body = resp.body ?: return@use null
                val html = body.source().use { source ->
                    source.request(MAX_HTML_BYTES)
                    source.buffer.clone().readUtf8(minOf(source.buffer.size, MAX_HTML_BYTES))
                }
                extractFromHtml(resp.request.url.toString(), html)
            }
        }.getOrNull()
    }

    companion object {
        private const val MAX_HTML_BYTES = 512L * 1024L
        private const val DEFAULT_MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        private val metaTagRegex = Regex("""<meta\s+[^>]*>""", RegexOption.IGNORE_CASE)
        private val attrRegex = Regex("""([a-zA-Z0-9:_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
        private val titleTagRegex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val videoOrSourceTagRegex = Regex("""<(?:video|source)\s+[^>]*>""", RegexOption.IGNORE_CASE)
        private val jsonLdRegex = Regex(
            """<script[^>]*type\s*=\s*["']application/ld\+json["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        fun extractFromHtml(pageUrl: String, html: String): ExtractedHtmlMedia {
            var ogTitle: String? = null
            var ogImage: String? = null
            val rawCandidates = LinkedHashSet<String>()
            var drmDetected = false

            // 1. Parse <meta> tags for og:video, og:title, og:image, twitter:player:stream
            metaTagRegex.findAll(html).forEach { match ->
                val attrs = parseAttributes(match.value)
                val key = (attrs["property"] ?: attrs["name"] ?: "").lowercase()
                val content = decodeHtmlEntities(attrs["content"].orEmpty()).trim()
                if (content.isEmpty()) return@forEach

                when (key) {
                    "og:title", "twitter:title" -> if (ogTitle == null) ogTitle = content
                    "og:image", "twitter:image" -> if (ogImage == null) ogImage = resolveUrl(pageUrl, content)
                    "og:video", "og:video:url", "og:video:secure_url", "twitter:player:stream" -> {
                        resolveUrl(pageUrl, content)?.let { rawCandidates.add(it) }
                    }
                }
            }

            // Fallback <title>
            if (ogTitle.isNullOrBlank()) {
                ogTitle = titleTagRegex.find(html)?.groupValues?.getOrNull(1)
                    ?.let { decodeHtmlEntities(it).trim() }
                    ?.takeIf { it.isNotBlank() }
            }

            // 2. Parse <video src="..."> and <source src="...">
            videoOrSourceTagRegex.findAll(html).forEach { match ->
                val attrs = parseAttributes(match.value)
                val src = decodeHtmlEntities(attrs["src"] ?: attrs["data-src"] ?: "").trim()
                if (src.isNotEmpty()) {
                    if (src.startsWith("blob:", ignoreCase = true)) {
                        drmDetected = true
                    } else {
                        resolveUrl(pageUrl, src)?.let { rawCandidates.add(it) }
                    }
                }
            }

            // 3. Parse JSON-LD VideoObject contentUrl / thumbnailUrl / name
            jsonLdRegex.findAll(html).forEach { match ->
                val jsonBody = match.groupValues.getOrNull(1)?.trim().orEmpty()
                if (jsonBody.isNotEmpty()) {
                    parseJsonLdBlock(pageUrl, jsonBody, rawCandidates) { title, thumb ->
                        if (ogTitle.isNullOrBlank() && !title.isNullOrBlank()) ogTitle = title
                        if (ogImage.isNullOrBlank() && !thumb.isNullOrBlank()) ogImage = thumb
                    }
                }
            }

            // 4. Filter strictly through MediaSnifferFilter so only real media URLs pass
            val validMedia = mutableListOf<String>()
            val seenCanonical = HashSet<String>()
            for (candidate in rawCandidates) {
                when (val decision = MediaSnifferFilter.classifyCandidate(candidate)) {
                    is SniffDecision.Captured -> {
                        if (seenCanonical.add(decision.canonicalKey)) {
                            validMedia.add(candidate)
                        }
                    }
                    is SniffDecision.BlockedDrm -> drmDetected = true
                    SniffDecision.Ignored -> Unit
                }
            }

            return ExtractedHtmlMedia(
                title = ogTitle,
                thumbnailUrl = ogImage,
                mediaUrls = validMedia,
                drmDetected = drmDetected
            )
        }

        private val jsonLdContentUrlRegex = Regex(
            """"contentUrl"\s*:\s*"([^"]+)"""",
            RegexOption.IGNORE_CASE
        )

        private fun parseJsonLdBlock(
            pageUrl: String,
            jsonBody: String,
            outUrls: MutableSet<String>,
            onMeta: (title: String?, thumb: String?) -> Unit
        ) {
            val parsedWithOrgJson = runCatching {
                if (jsonBody.startsWith("[")) {
                    val arr = JSONArray(jsonBody)
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { inspectJsonObject(pageUrl, it, outUrls, onMeta) }
                    }
                } else {
                    inspectJsonObject(pageUrl, JSONObject(jsonBody), outUrls, onMeta)
                }
                true
            }.getOrDefault(false)

            // Resilient fallback for slightly malformed JSON-LD or non-Android JVM environments
            if (!parsedWithOrgJson || outUrls.isEmpty()) {
                jsonLdContentUrlRegex.findAll(jsonBody).forEach { m ->
                    val raw = m.groupValues[1].replace("\\/", "/").trim()
                    resolveUrl(pageUrl, raw)?.let { outUrls.add(it) }
                }
            }
        }

        private fun inspectJsonObject(
            pageUrl: String,
            obj: JSONObject,
            outUrls: MutableSet<String>,
            onMeta: (title: String?, thumb: String?) -> Unit
        ) {
            val contentUrl = obj.optString("contentUrl").trim()
            if (contentUrl.isNotEmpty()) {
                resolveUrl(pageUrl, contentUrl)?.let { outUrls.add(it) }
            }
            val name = obj.optString("name").trim().takeIf { it.isNotEmpty() }
            val thumb = when (val rawThumb = obj.opt("thumbnailUrl")) {
                is String -> resolveUrl(pageUrl, rawThumb)
                is JSONArray -> rawThumb.optString(0)?.let { resolveUrl(pageUrl, it) }
                else -> null
            }
            if (name != null || thumb != null) {
                onMeta(name, thumb)
            }

            val graph = obj.optJSONArray("@graph")
            if (graph != null) {
                for (i in 0 until graph.length()) {
                    graph.optJSONObject(i)?.let { inspectJsonObject(pageUrl, it, outUrls, onMeta) }
                }
            }
            obj.optJSONObject("video")?.let { inspectJsonObject(pageUrl, it, outUrls, onMeta) }
        }

        private fun parseAttributes(tag: String): Map<String, String> {
            val map = HashMap<String, String>()
            attrRegex.findAll(tag).forEach { m ->
                val key = m.groupValues[1].lowercase()
                val value = m.groupValues[2].ifEmpty { m.groupValues[3] }
                map[key] = value
            }
            return map
        }

        private fun resolveUrl(baseUrl: String, raw: String): String? {
            if (raw.isBlank()) return null
            if (raw.startsWith("blob:", ignoreCase = true)) return raw
            return runCatching { URI(baseUrl).resolve(raw).toString() }.getOrNull()
        }

        private fun decodeHtmlEntities(input: String): String {
            return input
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
        }
    }
}
