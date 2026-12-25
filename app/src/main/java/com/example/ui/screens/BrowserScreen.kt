package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.browser.BrowserAdBlocker
import com.example.browser.BrowserDownloadSelection
import com.example.browser.BrowserUiState
import com.example.browser.CapturedMediaItem
import com.example.browser.HttpHeadersBundle
import com.example.browser.SnifferJsScript
import com.example.ui.BrowserNavigationEvent
import com.example.ui.components.BrowserBookmarksBottomSheet
import com.example.ui.components.BrowserTabsBottomSheet
import com.example.ui.components.CapturedMediaBottomSheet
import com.example.ui.motion.StudioMotion
import com.example.ui.motion.pressScaleHaptic
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentEnd
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioElevatedSurface
import com.example.ui.theme.StudioGlassSurface
import com.example.ui.theme.StudioMonoLabel
import com.example.ui.theme.StudioOnAccent
import com.example.ui.theme.StudioSpacing
import com.example.ui.theme.StudioSuccess
import kotlinx.coroutines.flow.SharedFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    uiState: BrowserUiState,
    navigationRequests: SharedFlow<BrowserNavigationEvent>,
    animationsEnabled: Boolean,
    onAddressChanged: (String) -> Unit,
    onSubmitAddress: () -> Unit,
    onOpenUrlInActiveTab: (String) -> Unit,
    onCreateNewTab: () -> Unit,
    onSwitchTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onOpenTabsSheet: () -> Unit,
    onDismissTabsSheet: () -> Unit,
    onToggleBookmark: () -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onOpenBookmarksSheet: () -> Unit,
    onDismissBookmarksSheet: () -> Unit,
    onToggleAdBlocker: () -> Unit,
    onAdOrPopupBlocked: (tabId: String) -> Unit,
    onPageStarted: (tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onPageProgressChanged: (tabId: String, progress: Int) -> Unit,
    onPageFinished: (tabId: String, url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean) -> Unit,
    onInterceptedRequest: (tabId: String, request: WebResourceRequest, fallbackUserAgent: String, fallbackPageUrl: String?) -> Unit,
    onCandidateDetected: (tabId: String, url: String, mimeType: String?, resolution: String?, headers: HttpHeadersBundle, posterHint: String?, durationHintSec: Long, contextHint: String?) -> Unit,
    onSubtitleDetected: (tabId: String, url: String, lang: String?, label: String?) -> Unit,
    onPageContextDetected: (tabId: String, posterUrl: String?, contextHint: String?) -> Unit,
    onDrmDetected: (tabId: String, reason: String?) -> Unit,
    onOpenCapturedSheet: () -> Unit,
    onDismissCapturedSheet: () -> Unit,
    onSelectVariant: (mediaId: String, variantId: String) -> Unit,
    onDownloadCapturedItem: (item: CapturedMediaItem, selection: BrowserDownloadSelection) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val webViewPool = remember { mutableStateMapOf<String, WebView>() }
    val latestUrlByTab = remember { mutableStateMapOf<String, AtomicReference<String>>() }
    val adBlockerFlag = remember { AtomicBoolean(uiState.adBlockerEnabled) }

    val latestOnAdOrPopupBlocked by rememberUpdatedState(onAdOrPopupBlocked)
    val latestOnPageStarted by rememberUpdatedState(onPageStarted)
    val latestOnPageProgressChanged by rememberUpdatedState(onPageProgressChanged)
    val latestOnPageFinished by rememberUpdatedState(onPageFinished)
    val latestOnInterceptedRequest by rememberUpdatedState(onInterceptedRequest)
    val latestOnCandidateDetected by rememberUpdatedState(onCandidateDetected)
    val latestOnSubtitleDetected by rememberUpdatedState(onSubtitleDetected)
    val latestOnPageContextDetected by rememberUpdatedState(onPageContextDetected)
    val latestOnDrmDetected by rememberUpdatedState(onDrmDetected)

    LaunchedEffect(uiState.adBlockerEnabled) {
        adBlockerFlag.set(uiState.adBlockerEnabled)
    }

    // Destroy WebViews belonging to closed tabs
    val tabIds = remember(uiState.tabs) { uiState.tabs.map { it.id }.toSet() }
    LaunchedEffect(tabIds) {
        val staleIds = webViewPool.keys.filter { it !in tabIds }
        staleIds.forEach { staleId ->
            webViewPool.remove(staleId)?.let { destroyWebViewSafely(it) }
            latestUrlByTab.remove(staleId)
        }
    }

    LaunchedEffect(navigationRequests) {
        navigationRequests.collect { event ->
            latestUrlByTab.getOrPut(event.tabId) { AtomicReference("") }.set(event.url)
            webViewPool[event.tabId]?.loadUrl(event.url)
        }
    }

    val activeTab = uiState.activeTab
    BackHandler(enabled = activeTab.canGoBack) {
        webViewPool[activeTab.id]?.goBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewPool.values.forEach { destroyWebViewSafely(it) }
            webViewPool.clear()
            latestUrlByTab.clear()
        }
    }

    fun getOrCreateWebView(ctx: Context, tabId: String, initialUrl: String): WebView {
        webViewPool[tabId]?.let { return it }

        val urlRef = latestUrlByTab.getOrPut(tabId) { AtomicReference(initialUrl) }
        return WebView(ctx).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                setSupportMultipleWindows(true)
                javaScriptCanOpenWindowsAutomatically = false
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }

            val ua = settings.userAgentString
            val jsBridge = object {
                @JavascriptInterface
                fun onMediaFound(url: String?, mime: String?, width: Int, height: Int) {
                    onMediaFoundDetailed(url, mime, width, height, "", 0, "")
                }

                @JavascriptInterface
                fun onMediaFoundDetailed(
                    url: String?,
                    mime: String?,
                    width: Int,
                    height: Int,
                    posterUrl: String?,
                    durationSec: Int,
                    contextHint: String?
                ) {
                    if (url.isNullOrBlank()) return
                    val res = if (height > 0) "${height}p" else null
                    val exactCookie = runCatching {
                        CookieManager.getInstance().getCookie(url)
                    }.getOrNull()
                    val referer = urlRef.get().takeIf { it.isNotBlank() }
                    latestOnCandidateDetected(
                        tabId,
                        url,
                        mime,
                        res,
                        HttpHeadersBundle(
                            userAgent = ua,
                            referer = referer,
                            cookie = exactCookie
                        ),
                        posterUrl?.takeIf { it.isNotBlank() },
                        durationSec.toLong().coerceAtLeast(0L),
                        contextHint?.takeIf { it.isNotBlank() }
                    )
                }

                @JavascriptInterface
                fun onSubtitleFound(url: String?, lang: String?, label: String?) {
                    if (url.isNullOrBlank()) return
                    latestOnSubtitleDetected(
                        tabId,
                        url,
                        lang?.takeIf { it.isNotBlank() },
                        label?.takeIf { it.isNotBlank() }
                    )
                }

                @JavascriptInterface
                fun onPageContext(posterUrl: String?, contextHint: String?) {
                    latestOnPageContextDetected(
                        tabId,
                        posterUrl?.takeIf { it.isNotBlank() },
                        contextHint?.takeIf { it.isNotBlank() }
                    )
                }

                @JavascriptInterface
                fun onDrmDetected(reason: String?) {
                    latestOnDrmDetected(tabId, reason)
                }
            }

            addJavascriptInterface(jsBridge, SnifferJsScript.BRIDGE_NAME)

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    latestOnPageProgressChanged(tabId, newProgress)
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?
                ): Boolean {
                    // Block pop-ups & pop-unders cleanly when Ad Blocker is enabled
                    if (adBlockerFlag.get()) {
                        latestOnAdOrPopupBlocked(tabId)
                        return false
                    }
                    val targetUrl = view?.hitTestResult?.extra
                    if (!targetUrl.isNullOrBlank() &&
                        (targetUrl.startsWith("http://") || targetUrl.startsWith("https://"))
                    ) {
                        view.loadUrl(targetUrl)
                    }
                    return false
                }
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val targetUrl = request?.url?.toString().orEmpty()
                    val scheme = request?.url?.scheme?.lowercase()
                    if (scheme != "http" && scheme != "https") {
                        return true
                    }
                    if (adBlockerFlag.get() &&
                        BrowserAdBlocker.shouldBlockPopupRedirect(
                            targetUrl = targetUrl,
                            currentPageUrl = urlRef.get()
                        )
                    ) {
                        latestOnAdOrPopupBlocked(tabId)
                        return true
                    }
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (!url.isNullOrBlank()) {
                        urlRef.set(url)
                        latestOnPageStarted(
                            tabId,
                            url,
                            view?.canGoBack() == true,
                            view?.canGoForward() == true
                        )
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (!url.isNullOrBlank()) {
                        urlRef.set(url)
                    }
                    view?.evaluateJavascript(SnifferJsScript.INJECTION_SCRIPT, null)
                    latestOnPageFinished(
                        tabId,
                        url.orEmpty(),
                        view?.title,
                        view?.canGoBack() == true,
                        view?.canGoForward() == true
                    )
                }

                override fun onLoadResource(view: WebView?, url: String?) {
                    super.onLoadResource(view, url)
                    if (!url.isNullOrBlank()) {
                        val exactCookie = runCatching {
                            CookieManager.getInstance().getCookie(url)
                        }.getOrNull()
                        val referer = urlRef.get().takeIf { it.isNotBlank() } ?: view?.url
                        latestOnCandidateDetected(
                            tabId,
                            url,
                            null,
                            null,
                            HttpHeadersBundle(
                                userAgent = ua,
                                referer = referer,
                                cookie = exactCookie
                            ),
                            null,
                            0L,
                            null
                        )
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    if (request != null) {
                        val reqUrl = request.url?.toString().orEmpty()
                        if (adBlockerFlag.get() &&
                            BrowserAdBlocker.shouldBlockRequest(reqUrl, request.isForMainFrame)
                        ) {
                            latestOnAdOrPopupBlocked(tabId)
                            return BrowserAdBlocker.emptyBlockedResponse()
                        }
                        latestOnInterceptedRequest(
                            tabId,
                            request,
                            ua,
                            urlRef.get().takeIf { it.isNotBlank() }
                        )
                    }
                    return null
                }
            }

            if (initialUrl.isNotBlank()) {
                loadUrl(initialUrl)
            }
            webViewPool[tabId] = this
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioBackground)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            BrowserTopAddressBar(
                addressInput = activeTab.addressInput,
                isLoading = activeTab.isLoading,
                canGoBack = activeTab.canGoBack,
                isBookmarked = uiState.isCurrentPageBookmarked,
                adBlockerEnabled = uiState.adBlockerEnabled,
                blockedAdsCount = activeTab.blockedAdsCount,
                tabCount = uiState.tabs.size,
                onAddressChanged = onAddressChanged,
                onSubmit = {
                    focusManager.clearFocus()
                    onSubmitAddress()
                },
                onBackClick = { webViewPool[activeTab.id]?.goBack() },
                onToggleBookmarkClick = onToggleBookmark,
                onOpenBookmarksClick = onOpenBookmarksSheet,
                onToggleAdBlockerClick = onToggleAdBlocker,
                onOpenTabsClick = onOpenTabsSheet,
                onReloadOrStopClick = {
                    val activeWebView = webViewPool[activeTab.id]
                    if (activeTab.isLoading) {
                        activeWebView?.stopLoading()
                    } else if (activeTab.currentUrl.isNotBlank()) {
                        activeWebView?.reload()
                    }
                }
            )

            if (activeTab.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(StudioElevatedSurface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((activeTab.loadProgress / 100f).coerceIn(0.06f, 1f))
                            .background(StudioBrushes.progressBar)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline)
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("browser_webview"),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            val wv = getOrCreateWebView(ctx, activeTab.id, activeTab.currentUrl)
                            (wv.parent as? ViewGroup)?.removeView(wv)
                            addView(wv)
                        }
                    },
                    update = { container ->
                        val targetWebView = getOrCreateWebView(
                            container.context,
                            activeTab.id,
                            activeTab.currentUrl
                        )
                        val currentlyAttached = if (container.childCount > 0) container.getChildAt(0) else null
                        if (currentlyAttached !== targetWebView) {
                            container.removeAllViews()
                            (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
                            container.addView(targetWebView)
                        }
                    }
                )

                CapturedVideoFab(
                    capturedCount = uiState.downloadableCount,
                    hasDrmWarning = uiState.drmWarningMessage != null,
                    animationsEnabled = animationsEnabled,
                    onClick = onOpenCapturedSheet,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(StudioSpacing.md)
                )
            }
        }

        if (uiState.isSheetVisible) {
            CapturedMediaBottomSheet(
                items = uiState.capturedMedia,
                pageSubtitles = uiState.capturedSubtitles,
                selectedVariants = uiState.selectedVariantByMediaId,
                drmWarningMessage = uiState.drmWarningMessage,
                animationsEnabled = animationsEnabled,
                onSelectVariant = onSelectVariant,
                onDownloadClick = onDownloadCapturedItem,
                onDismiss = onDismissCapturedSheet
            )
        }

        if (uiState.isTabsSheetVisible) {
            BrowserTabsBottomSheet(
                tabs = uiState.tabs,
                activeTabId = uiState.activeTabId,
                animationsEnabled = animationsEnabled,
                onSelectTab = onSwitchTab,
                onCloseTab = onCloseTab,
                onNewTab = onCreateNewTab,
                onDismiss = onDismissTabsSheet
            )
        }

        if (uiState.isBookmarksSheetVisible) {
            BrowserBookmarksBottomSheet(
                bookmarks = uiState.bookmarks,
                animationsEnabled = animationsEnabled,
                onOpenBookmark = onOpenUrlInActiveTab,
                onDeleteBookmark = onRemoveBookmark,
                onDismiss = onDismissBookmarksSheet
            )
        }
    }
}

private fun destroyWebViewSafely(webView: WebView) {
    runCatching {
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.stopLoading()
        webView.removeJavascriptInterface(SnifferJsScript.BRIDGE_NAME)
        webView.destroy()
    }
}

@Composable
private fun BrowserTopAddressBar(
    addressInput: String,
    isLoading: Boolean,
    canGoBack: Boolean,
    isBookmarked: Boolean,
    adBlockerEnabled: Boolean,
    blockedAdsCount: Int,
    tabCount: Int,
    onAddressChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onBackClick: () -> Unit,
    onToggleBookmarkClick: () -> Unit,
    onOpenBookmarksClick: () -> Unit,
    onToggleAdBlockerClick: () -> Unit,
    onOpenTabsClick: () -> Unit,
    onReloadOrStopClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val tabsCd = stringResource(R.string.cd_browser_tabs)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioBackground)
            .padding(horizontal = StudioSpacing.xs, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackClick,
                enabled = canGoBack,
                modifier = Modifier.testTag("browser_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_browser_back),
                    tint = if (canGoBack) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(StudioGlassSurface)
                    .border(
                        width = if (isFocused) 1.5.dp else 1.dp,
                        brush = if (isFocused) StudioBrushes.activeBorder else StudioBrushes.glassBorder,
                        shape = CircleShape
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = StudioSpacing.md, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (addressInput.isEmpty()) {
                            Text(
                                text = stringResource(R.string.browser_address_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = addressInput,
                            onValueChange = onAddressChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(StudioAccent),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isFocused = it.isFocused }
                                .testTag("browser_address_input")
                        )
                    }

                    IconButton(
                        onClick = onToggleBookmarkClick,
                        modifier = Modifier.testTag("browser_bookmark_star_button")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(R.string.cd_browser_bookmark),
                            tint = if (isBookmarked) StudioAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            IconButton(
                onClick = onReloadOrStopClick,
                modifier = Modifier.testTag("browser_reload_button")
            ) {
                Icon(
                    imageVector = if (isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                    contentDescription = stringResource(
                        if (isLoading) R.string.cd_browser_stop else R.string.cd_browser_reload
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Compact secondary power-toolbar: Ad Blocker with live blocked counter, Bookmarks, Multi-Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = StudioSpacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StudioSpacing.xs)
            ) {
                IconButton(
                    onClick = onToggleAdBlockerClick,
                    modifier = Modifier.testTag("browser_adblock_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (adBlockerEnabled) Icons.Filled.Shield else Icons.Outlined.Shield,
                            contentDescription = stringResource(R.string.cd_browser_adblock),
                            tint = if (adBlockerEnabled) StudioSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (adBlockerEnabled && blockedAdsCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = StudioSuccess.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, StudioSuccess.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "${blockedAdsCount} engellendi",
                            style = StudioMonoLabel.copy(fontSize = 10.sp),
                            color = StudioSuccess,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                IconButton(
                    onClick = onOpenBookmarksClick,
                    modifier = Modifier.testTag("browser_bookmarks_list_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bookmarks,
                        contentDescription = stringResource(R.string.cd_browser_bookmarks_list),
                        tint = StudioCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = tabsCd }
                        .clickable(
                            role = Role.Button,
                            onClick = onOpenTabsClick
                        )
                        .testTag("browser_tabs_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.5.dp, StudioCyan, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (tabCount > 99) "99" else tabCount.toString(),
                            style = StudioMonoLabel.copy(fontSize = 11.sp),
                            color = StudioCyan
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapturedVideoFab(
    capturedCount: Int,
    hasDrmWarning: Boolean,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isActive = capturedCount > 0
    val interactionSource = remember { MutableInteractionSource() }
    val pulseScale = remember { Animatable(1f) }

    val auraPulse = if (isActive && animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "fab_aura")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aura_ring"
        )
        value
    } else {
        0f
    }

    LaunchedEffect(capturedCount, animationsEnabled) {
        if (capturedCount > 0 && animationsEnabled) {
            pulseScale.animateTo(0.86f, tween(70))
            pulseScale.animateTo(1.10f, tween(110))
            pulseScale.animateTo(1.0f, StudioMotion.pillSpringSpec(true))
        } else {
            pulseScale.snapTo(1f)
        }
    }

    val contentColor by animateColorAsState(
        targetValue = when {
            isActive -> StudioOnAccent
            hasDrmWarning -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = StudioMotion.fastTweenSpec(animationsEnabled, 220),
        label = "fab_content_color"
    )

    Box(
        modifier = modifier
            .height(56.dp)
            .drawBehind {
                if (isActive) {
                    val spread = (8.dp.toPx() + auraPulse * 14.dp.toPx())
                    val ringAlpha = (1f - auraPulse) * 0.34f
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                StudioAccent.copy(alpha = ringAlpha),
                                StudioAccentEnd.copy(alpha = ringAlpha)
                            )
                        ),
                        topLeft = Offset(-spread / 2f, -spread / 2f),
                        size = Size(size.width + spread, size.height + spread),
                        cornerRadius = CornerRadius(size.height / 2f + spread / 2f, size.height / 2f + spread / 2f)
                    )
                }
            }
            .graphicsLayer {
                scaleX = pulseScale.value
                scaleY = pulseScale.value
                alpha = if (isActive || hasDrmWarning) 1f else 0.78f
            }
            .pressScaleHaptic(interactionSource, animationsEnabled)
            .clip(CircleShape)
            .background(
                brush = when {
                    isActive -> StudioBrushes.primaryCta
                    hasDrmWarning -> Brush.horizontalGradient(
                        listOf(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.errorContainer)
                    )
                    else -> Brush.horizontalGradient(listOf(StudioElevatedSurface, StudioElevatedSurface))
                }
            )
            .border(
                width = 1.dp,
                brush = when {
                    isActive -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.4f), Color.Transparent))
                    hasDrmWarning -> Brush.horizontalGradient(
                        listOf(MaterialTheme.colorScheme.error.copy(alpha = 0.6f), MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                    )
                    else -> StudioBrushes.glassBorder
                },
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag("browser_captured_fab"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.padding(horizontal = StudioSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StudioSpacing.sm)
        ) {
            Icon(
                imageVector = if (!isActive && hasDrmWarning) Icons.Filled.Lock else Icons.Filled.Download,
                contentDescription = stringResource(R.string.cd_browser_captured_fab),
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            if (isActive) {
                Surface(
                    shape = CircleShape,
                    color = StudioOnAccent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StudioOnAccent.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = capturedCount.toString(),
                        style = StudioMonoLabel,
                        color = contentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}
