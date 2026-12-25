package com.example.browser

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.core.SystemChecks
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

data class HeadlessSniffResult(
    val pageTitle: String,
    val capturedCandidates: List<CapturedMediaItem>,
    val drmDetected: Boolean
)

class HeadlessWebViewSniffer(
    private val context: Context
) {

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun sniffPage(
        pageUrl: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS
    ): HeadlessSniffResult = withContext(Dispatchers.Main) {
        if (SystemChecks.extractValidUrl(pageUrl) == null) {
            return@withContext HeadlessSniffResult("", emptyList(), false)
        }

        val candidates = CopyOnWriteArrayList<CapturedMediaItem>()
        val seenKeys = HashSet<String>()
        val drmFlag = AtomicBoolean(false)
        val firstMediaSignal = CompletableDeferred<Unit>()
        var pageTitle = ""

        val webView = WebView(context.applicationContext)
        val userAgent = webView.settings.userAgentString

        fun recordCandidate(
            rawUrl: String,
            mimeType: String?,
            resolution: String?,
            refererOverride: String? = null,
            originOverride: String? = null
        ) {
            when (val decision = MediaSnifferFilter.classifyCandidate(rawUrl, mimeType)) {
                SniffDecision.Ignored -> Unit
                is SniffDecision.BlockedDrm -> {
                    drmFlag.set(true)
                }
                is SniffDecision.Captured -> {
                    synchronized(seenKeys) {
                        if (!seenKeys.add(decision.canonicalKey)) return
                    }
                    val exactCookie = runCatching {
                        CookieManager.getInstance().getCookie(rawUrl)
                    }.getOrNull()
                    val headers = HttpHeadersBundle(
                        userAgent = userAgent,
                        referer = refererOverride ?: pageUrl,
                        origin = originOverride,
                        cookie = exactCookie
                    )
                    val item = CapturedMediaItem(
                        id = decision.canonicalKey,
                        url = rawUrl,
                        title = MediaSnifferFilter.deriveTitle(rawUrl, pageTitle),
                        format = decision.format,
                        mimeType = decision.mimeType,
                        resolutionLabel = resolution,
                        headers = headers
                    )
                    candidates.add(item)
                    if (!firstMediaSignal.isCompleted) {
                        firstMediaSignal.complete(Unit)
                    }
                }
            }
        }

        try {
            webView.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                loadsImagesAutomatically = false
                blockNetworkImage = true
            }

            val jsBridge = object {
                @JavascriptInterface
                fun onMediaFound(url: String?, mime: String?, width: Int, height: Int) {
                    if (url.isNullOrBlank()) return
                    val res = if (height > 0) "${height}p" else null
                    recordCandidate(url, mime, res)
                }

                @JavascriptInterface
                fun onDrmDetected(reason: String?) {
                    drmFlag.set(true)
                }
            }

            webView.addJavascriptInterface(jsBridge, SnifferJsScript.BRIDGE_NAME)
            webView.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val scheme = request?.url?.scheme?.lowercase()
                    return scheme != "http" && scheme != "https"
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString()
                    if (!reqUrl.isNullOrBlank()) {
                        val reqHeaders = request.requestHeaders.orEmpty()
                        val accept = reqHeaders["Accept"] ?: reqHeaders["accept"]
                        val referer = reqHeaders["Referer"] ?: reqHeaders["referer"]
                        val origin = reqHeaders["Origin"] ?: reqHeaders["origin"]
                        recordCandidate(reqUrl, accept, null, referer, origin)
                    }
                    return null
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    pageTitle = view?.title.orEmpty()
                    view?.evaluateJavascript(SnifferJsScript.INJECTION_SCRIPT, null)
                }

                override fun onLoadResource(view: WebView?, url: String?) {
                    super.onLoadResource(view, url)
                    if (!url.isNullOrBlank()) {
                        recordCandidate(url, null, null)
                    }
                }
            }

            webView.loadUrl(pageUrl)

            val captured = withTimeoutOrNull(timeoutMs) {
                firstMediaSignal.await()
                // Brief grace period to let master playlist or higher-quality variant arrive
                delay(700L)
                true
            } ?: false

            if (!captured && candidates.isEmpty()) {
                webView.evaluateJavascript(SnifferJsScript.INJECTION_SCRIPT, null)
                delay(400L)
            }

            val sorted = candidates.sortedByDescending { candidate ->
                when (candidate.format) {
                    CapturedMediaFormat.HLS -> 5
                    CapturedMediaFormat.DASH -> 4
                    CapturedMediaFormat.MP4 -> 3
                    CapturedMediaFormat.WEBM -> 2
                    CapturedMediaFormat.MOV -> 2
                    CapturedMediaFormat.VIDEO -> 1
                }
            }

            HeadlessSniffResult(
                pageTitle = pageTitle,
                capturedCandidates = sorted,
                drmDetected = drmFlag.get()
            )
        } finally {
            runCatching {
                webView.stopLoading()
                webView.removeJavascriptInterface(SnifferJsScript.BRIDGE_NAME)
                webView.loadUrl("about:blank")
                webView.destroy()
            }
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS: Long = 15_000L
    }
}
