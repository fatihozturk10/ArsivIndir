package com.example.worker

import com.example.browser.HttpHeadersBundle
import com.example.core.SystemChecks
import okhttp3.Request

/**
 * Formats captured WebView HTTP headers (User-Agent, Referer, Origin, Cookie) safely
 * for OkHttp, yt-dlp, and FFmpeg (-headers with CRLF line endings + -user_agent).
 */
object HttpHeaderFormatter {

    fun applyToOkHttp(builder: Request.Builder, headers: HttpHeadersBundle): Request.Builder {
        sanitizedEntries(headers).forEach { (name, value) ->
            builder.header(name, value)
        }
        return builder
    }

    /**
     * Returns FFmpeg-compatible CRLF-terminated header string for `-headers`,
     * excluding `User-Agent` which FFmpeg expects via `-user_agent`.
     * Every header line ends with `\r\n`.
     */
    fun buildFfmpegHeadersString(headers: HttpHeadersBundle): String {
        val sb = StringBuilder()
        sanitizedEntries(headers)
            .filterNot { (name, _) -> name.equals("User-Agent", ignoreCase = true) }
            .forEach { (name, value) ->
                sb.append(name).append(": ").append(value).append("\r\n")
            }
        return sb.toString()
    }

    /**
     * Builds the ordered argument list (`-user_agent`, `<ua>`, `-headers`, `<CRLF block>`)
     * suitable for passing directly to FFmpeg input options.
     */
    fun buildFfmpegInputArgs(headers: HttpHeadersBundle): List<String> {
        val args = mutableListOf<String>()
        SystemChecks.sanitizeHeaderValue(headers.userAgent)?.let { ua ->
            args.add("-user_agent")
            args.add(ua)
        }
        val headerBlock = buildFfmpegHeadersString(headers)
        if (headerBlock.isNotEmpty()) {
            args.add("-headers")
            args.add(headerBlock)
        }
        return args
    }

    /**
     * Returns `(HeaderName, SanitizedValue)` pairs for `yt-dlp --add-header "Name:Value"`.
     */
    fun sanitizedEntries(headers: HttpHeadersBundle): List<Pair<String, String>> {
        val ordered = LinkedHashMap<String, String>()
        headers.extraHeaders.forEach { (rawKey, rawVal) ->
            val key = SystemChecks.sanitizeHeaderValue(rawKey)?.replace(":", "")
            val value = SystemChecks.sanitizeHeaderValue(rawVal)
            if (!key.isNullOrBlank() && !value.isNullOrBlank()) {
                ordered[key] = value
            }
        }
        SystemChecks.sanitizeHeaderValue(headers.userAgent)?.let { ordered["User-Agent"] = it }
        SystemChecks.sanitizeHeaderValue(headers.referer)?.let { ordered["Referer"] = it }
        SystemChecks.sanitizeHeaderValue(headers.origin)?.let { ordered["Origin"] = it }
        SystemChecks.sanitizeHeaderValue(headers.cookie)?.let { ordered["Cookie"] = it }
        return ordered.entries.map { it.key to it.value }
    }
}
