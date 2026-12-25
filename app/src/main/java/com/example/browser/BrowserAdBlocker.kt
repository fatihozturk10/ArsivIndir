package com.example.browser

import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.net.URI
import java.util.Locale

/**
 * Lightweight, high-speed in-app browser ad & pop-up blocker.
 * Blocks ad networks, trackers, and pop-under redirect domains while
 * explicitly preserving legitimate video streams (.m3u8, .mpd, .mp4, .webm).
 */
object BrowserAdBlocker {

    private val blockedHosts = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "adnxs.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "propellerclick.com",
        "exoclick.com",
        "exosrv.com",
        "juicyads.com",
        "hilltopads.net",
        "clickadu.com",
        "adsterra.com",
        "highperformanceformat.com",
        "profitablegatecpm.com",
        "effectivegatecpm.com",
        "outbrain.com",
        "taboola.com",
        "mgid.com",
        "criteo.com",
        "criteo.net",
        "adskeeper.co.uk",
        "monetag.com",
        "trafficjunky.net",
        "trafficfactory.biz",
        "revcontent.com",
        "zedo.com",
        "adcolony.com",
        "unityads.unity3d.com",
        "applovin.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "smartadserver.com",
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "mc.yandex.ru",
        "adform.net",
        "serving-sys.com",
        "moatads.com",
        "adsafeprotected.com",
        "betting-redirect.com",
        "onclickalgo.com",
        "onclkds.com",
        "onclasrv.com",
        "pushame.com",
        "pushance.com",
        "realsrv.com",
        "syndication.realsrv.com",
        "a.realsrv.com",
        "tsyndicate.com",
        "betterbanners.org",
        "admaven.com",
        "dolohen.com",
        "chaturbate.com",
        "livejasmin.com"
    )

    private val blockedPathTokens = listOf(
        "/pagead/",
        "/adserver/",
        "/popunder",
        "/pop-under",
        "/popupad",
        "/banner_ad",
        "/ads/vast",
        "/vast.xml",
        "/vpaid",
        "googlesyndication",
        "doubleclick"
    )

    private val videoSafeExtensions = listOf(".m3u8", ".mpd", ".mp4", ".webm", ".mov", ".ts", ".m4s", ".vtt", ".srt")

    fun shouldBlockRequest(url: String, isMainFrame: Boolean = false): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase(Locale.ROOT)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false

        val host = extractHost(lower) ?: return false
        if (matchesBlockedHost(host)) {
            return true
        }

        if (isMainFrame) return false

        val pathAndQuery = lower.substringAfter(host, "")
        val pathOnly = pathAndQuery.substringBefore('?').substringBefore('#')
        // Never accidentally block genuine media streams on non-ad hosts
        if (videoSafeExtensions.any { pathOnly.endsWith(it) }) {
            return false
        }

        return blockedPathTokens.any { pathAndQuery.contains(it) }
    }

    fun shouldBlockPopupRedirect(targetUrl: String, currentPageUrl: String?): Boolean {
        val lower = targetUrl.trim().lowercase(Locale.ROOT)
        if (lower.startsWith("intent:") ||
            lower.startsWith("market:") ||
            lower.startsWith("tel:") ||
            lower.startsWith("sms:") ||
            lower.startsWith("mailto:") ||
            lower.startsWith("javascript:")
        ) {
            return true
        }
        val targetHost = extractHost(lower) ?: return true
        if (matchesBlockedHost(targetHost)) return true

        val currentHost = currentPageUrl?.let { extractHost(it.lowercase(Locale.ROOT)) }
        if (currentHost != null && targetHost != currentHost) {
            if (blockedPathTokens.any { lower.contains(it) }) return true
        }
        return false
    }

    fun matchesBlockedHost(host: String): Boolean {
        val clean = host.trim().lowercase(Locale.ROOT).removePrefix("www.")
        if (clean in blockedHosts) return true
        return blockedHosts.any { blocked -> clean.endsWith(".$blocked") }
    }

    fun emptyBlockedResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    private fun extractHost(url: String): String? {
        return runCatching { URI(url).host?.lowercase(Locale.ROOT) }.getOrNull()
    }
}
