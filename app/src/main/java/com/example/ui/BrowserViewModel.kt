package com.example.ui

import android.app.Application
import android.net.Uri
import android.webkit.WebResourceRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.R
import com.example.browser.BrowserDownloadSelection
import com.example.browser.BrowserTab
import com.example.browser.BrowserUiState
import com.example.browser.CapturedMediaItem
import com.example.browser.CapturedSubtitleTrack
import com.example.browser.HttpHeadersBundle
import com.example.browser.MediaContentTag
import com.example.browser.MediaSnifferFilter
import com.example.browser.WebViewMediaSniffer
import com.example.core.DownloadErrorMapper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class BrowserNavigationEvent(
    val tabId: String,
    val url: String
)

class BrowserViewModel(
    private val app: Application,
    private val container: AppContainer
) : AndroidViewModel(app) {

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private val _navigationRequests = MutableSharedFlow<BrowserNavigationEvent>(extraBufferCapacity = 4)
    val navigationRequests: SharedFlow<BrowserNavigationEvent> = _navigationRequests.asSharedFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val tabCounter = AtomicInteger(1)
    private val sniffersByTab = ConcurrentHashMap<String, WebViewMediaSniffer>()

    init {
        viewModelScope.launch {
            container.settingsRepository.settingsFlow.collect { userSettings ->
                _uiState.update { state ->
                    state.copy(
                        adBlockerEnabled = userSettings.adBlockerEnabled,
                        bookmarks = userSettings.bookmarks
                    )
                }
            }
        }
    }

    private fun snifferFor(tabId: String): WebViewMediaSniffer {
        return sniffersByTab.getOrPut(tabId) {
            WebViewMediaSniffer(
                hlsParser = container.hlsPlaylistParser,
                scope = viewModelScope,
                getPageTitle = {
                    _uiState.value.tabs.firstOrNull { it.id == tabId }?.pageTitle.orEmpty()
                },
                getPagePoster = {
                    _uiState.value.tabs.firstOrNull { it.id == tabId }?.pagePosterUrl
                },
                getPageContextHint = {
                    _uiState.value.tabs.firstOrNull { it.id == tabId }?.pageContextHint
                },
                onMediaUpserted = { item, defaultVariantId, childManifestKeys ->
                    upsertCapturedMedia(tabId, item, defaultVariantId, childManifestKeys)
                },
                onSubtitleCaptured = { subtitleTrack ->
                    upsertCapturedSubtitle(tabId, subtitleTrack)
                },
                onDrmBlocked = { msg ->
                    publishDrmWarning(tabId, msg)
                }
            )
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) transform(tab) else tab
                }
            )
        }
    }

    fun onAddressInputChanged(input: String) {
        val activeId = _uiState.value.activeTabId
        updateTab(activeId) { it.copy(addressInput = input) }
    }

    fun submitAddress() {
        val tab = _uiState.value.activeTab
        val normalized = normalizeBrowserUrl(tab.addressInput)
        if (normalized == null) {
            _snackbarMessages.tryEmit(app.getString(R.string.error_invalid_url))
            return
        }
        updateTab(tab.id) { it.copy(addressInput = normalized, currentUrl = normalized) }
        _navigationRequests.tryEmit(BrowserNavigationEvent(tab.id, normalized))
    }

    fun openUrlInActiveTab(url: String) {
        val normalized = normalizeBrowserUrl(url) ?: return
        val tabId = _uiState.value.activeTabId
        updateTab(tabId) { it.copy(addressInput = normalized, currentUrl = normalized) }
        _uiState.update { it.copy(isBookmarksSheetVisible = false) }
        _navigationRequests.tryEmit(BrowserNavigationEvent(tabId, normalized))
    }

    fun createNewTab(initialUrl: String = BrowserUiState.DEFAULT_HOME_URL) {
        val newId = "tab_${tabCounter.incrementAndGet()}"
        val newTab = BrowserTab(
            id = newId,
            addressInput = initialUrl,
            currentUrl = initialUrl
        )
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs + newTab,
                activeTabId = newId,
                isTabsSheetVisible = false
            )
        }
    }

    fun switchTab(tabId: String) {
        if (_uiState.value.tabs.none { it.id == tabId }) return
        _uiState.update { state ->
            state.copy(
                activeTabId = tabId,
                isTabsSheetVisible = false
            )
        }
    }

    fun closeTab(tabId: String) {
        sniffersByTab.remove(tabId)
        _uiState.update { state ->
            if (state.tabs.size <= 1) {
                val freshId = "tab_${tabCounter.incrementAndGet()}"
                state.copy(
                    tabs = listOf(BrowserTab(id = freshId)),
                    activeTabId = freshId,
                    isTabsSheetVisible = false
                )
            } else {
                val remaining = state.tabs.filterNot { it.id == tabId }
                val nextActive = if (state.activeTabId == tabId) {
                    remaining.last().id
                } else {
                    state.activeTabId
                }
                state.copy(
                    tabs = remaining,
                    activeTabId = nextActive
                )
            }
        }
    }

    fun openTabsSheet() {
        _uiState.update { it.copy(isTabsSheetVisible = true, isBookmarksSheetVisible = false) }
    }

    fun dismissTabsSheet() {
        _uiState.update { it.copy(isTabsSheetVisible = false) }
    }

    fun openBookmarksSheet() {
        _uiState.update { it.copy(isBookmarksSheetVisible = true, isTabsSheetVisible = false) }
    }

    fun dismissBookmarksSheet() {
        _uiState.update { it.copy(isBookmarksSheetVisible = false) }
    }

    fun toggleCurrentPageBookmark() {
        val tab = _uiState.value.activeTab
        val url = tab.currentUrl.trim()
        if (url.isBlank()) return
        viewModelScope.launch {
            val added = container.settingsRepository.toggleBookmark(
                url = url,
                title = tab.pageTitle.ifBlank { url }
            )
            _snackbarMessages.tryEmit(
                app.getString(
                    if (added) R.string.browser_bookmark_added else R.string.browser_bookmark_removed
                )
            )
        }
    }

    fun removeBookmark(url: String) {
        viewModelScope.launch {
            container.settingsRepository.removeBookmark(url)
        }
    }

    fun toggleAdBlocker() {
        val next = !_uiState.value.adBlockerEnabled
        viewModelScope.launch {
            container.settingsRepository.setAdBlockerEnabled(next)
            _snackbarMessages.tryEmit(
                app.getString(
                    if (next) R.string.browser_adblock_on else R.string.browser_adblock_off
                )
            )
        }
    }

    fun onAdOrPopupBlocked(tabId: String) {
        updateTab(tabId) { it.copy(blockedAdsCount = it.blockedAdsCount + 1) }
    }

    fun onPageStarted(tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean) {
        val currentTab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        val previousHostPath = normalizePageIdentity(currentTab?.currentUrl.orEmpty())
        val nextHostPath = normalizePageIdentity(url)
        val navigatedToNewPage = previousHostPath.isNotEmpty() && previousHostPath != nextHostPath

        if (navigatedToNewPage) {
            snifferFor(tabId).resetForNewPage()
        }

        updateTab(tabId) { current ->
            current.copy(
                addressInput = url,
                currentUrl = url,
                isLoading = true,
                loadProgress = 12,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                capturedMedia = if (navigatedToNewPage) emptyList() else current.capturedMedia,
                capturedSubtitles = if (navigatedToNewPage) emptyList() else current.capturedSubtitles,
                pagePosterUrl = if (navigatedToNewPage) null else current.pagePosterUrl,
                pageContextHint = if (navigatedToNewPage) null else current.pageContextHint,
                drmWarningMessage = if (navigatedToNewPage) null else current.drmWarningMessage,
                selectedVariantByMediaId = if (navigatedToNewPage) emptyMap() else current.selectedVariantByMediaId,
                blockedAdsCount = if (navigatedToNewPage) 0 else current.blockedAdsCount
            )
        }
    }

    fun onPageProgressChanged(tabId: String, progress: Int) {
        updateTab(tabId) {
            it.copy(
                loadProgress = progress.coerceIn(0, 100),
                isLoading = progress in 1..99
            )
        }
    }

    fun onPageFinished(tabId: String, url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean) {
        updateTab(tabId) { current ->
            val safeTitle = title?.trim().orEmpty()
            val refreshedMedia = if (safeTitle.isNotBlank()) {
                current.capturedMedia.map { item ->
                    if (item.title.startsWith("Yakalanan") || item.title.endsWith("Video")) {
                        item.copy(title = MediaSnifferFilter.deriveTitle(item.url, safeTitle))
                    } else {
                        item
                    }
                }
            } else {
                current.capturedMedia
            }
            current.copy(
                addressInput = url.ifBlank { current.addressInput },
                currentUrl = url.ifBlank { current.currentUrl },
                pageTitle = safeTitle,
                isLoading = false,
                loadProgress = 100,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                capturedMedia = refreshedMedia
            )
        }
    }

    fun onInterceptedNetworkRequest(
        tabId: String,
        request: WebResourceRequest,
        fallbackUserAgent: String,
        fallbackPageUrl: String?
    ) {
        snifferFor(tabId).onInterceptedRequest(request, fallbackUserAgent, fallbackPageUrl)
    }

    fun onCandidateDetected(
        tabId: String,
        rawUrl: String,
        mimeType: String?,
        resolutionHint: String?,
        headers: HttpHeadersBundle,
        posterHint: String? = null,
        durationHintSec: Long = 0L,
        contextHint: String? = null
    ) {
        snifferFor(tabId).onJsMediaCandidate(
            rawUrl = rawUrl,
            mimeType = mimeType,
            resolutionHint = resolutionHint,
            headers = headers,
            posterHint = posterHint,
            durationHintSec = durationHintSec,
            contextHint = contextHint
        )
    }

    fun onSubtitleDetected(tabId: String, rawUrl: String, lang: String?, label: String?) {
        snifferFor(tabId).onJsSubtitleCandidate(rawUrl, lang, label)
    }

    fun onPageContextDetected(tabId: String, posterUrl: String?, contextHint: String?) {
        val cleanPoster = posterUrl?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
        val cleanHint = contextHint?.trim()?.takeIf { it.length >= 2 }
        if (cleanPoster == null && cleanHint == null) return
        updateTab(tabId) { tab ->
            val updatedMedia = tab.capturedMedia.map { item ->
                item.copy(
                    posterUrl = item.posterUrl ?: cleanPoster,
                    sourceHint = item.sourceHint ?: cleanHint
                )
            }
            tab.copy(
                pagePosterUrl = cleanPoster ?: tab.pagePosterUrl,
                pageContextHint = cleanHint ?: tab.pageContextHint,
                capturedMedia = updatedMedia
            )
        }
    }

    fun onDrmDetected(tabId: String, reason: String? = null) {
        snifferFor(tabId).onDrmSignal(reason)
    }

    private fun publishDrmWarning(tabId: String, message: String) {
        updateTab(tabId) {
            it.copy(drmWarningMessage = message.ifBlank { app.getString(R.string.browser_drm_warning) })
        }
    }

    private fun upsertCapturedSubtitle(tabId: String, track: CapturedSubtitleTrack) {
        updateTab(tabId) { tab ->
            if (tab.capturedSubtitles.any { it.id == track.id }) {
                tab
            } else {
                tab.copy(capturedSubtitles = tab.capturedSubtitles + track)
            }
        }
    }

    private fun upsertCapturedMedia(
        tabId: String,
        incoming: CapturedMediaItem,
        defaultVariantId: String?,
        childManifestKeys: Set<String>
    ) {
        updateTab(tabId) { tab ->
            val keysToRemove = buildSet {
                addAll(childManifestKeys)
                incoming.hlsVariants.forEach { add(MediaSnifferFilter.canonicalizeUrl(it.streamUrl)) }
                incoming.audioTracks.forEach { tr -> tr.streamUrl?.let { add(MediaSnifferFilter.canonicalizeUrl(it)) } }
                incoming.subtitleTracks.forEach { sub -> add(MediaSnifferFilter.canonicalizeUrl(sub.url)) }
            }

            val existing = tab.capturedMedia.firstOrNull { it.id == incoming.id }
            val merged = if (existing != null) {
                existing.copy(
                    url = incoming.url,
                    headers = incoming.headers,
                    mimeType = incoming.mimeType ?: existing.mimeType,
                    resolutionLabel = incoming.resolutionLabel ?: existing.resolutionLabel,
                    contentLengthBytes = if (incoming.contentLengthBytes > 0L) {
                        incoming.contentLengthBytes
                    } else {
                        existing.contentLengthBytes
                    },
                    isEstimatedSize = if (incoming.contentLengthBytes > 0L) {
                        incoming.isEstimatedSize
                    } else {
                        existing.isEstimatedSize
                    },
                    durationSeconds = if (incoming.durationSeconds > 0L) {
                        incoming.durationSeconds
                    } else {
                        existing.durationSeconds
                    },
                    hlsVariants = if (incoming.hlsVariants.isNotEmpty()) {
                        incoming.hlsVariants
                    } else {
                        existing.hlsVariants
                    },
                    audioTracks = if (incoming.audioTracks.isNotEmpty()) {
                        incoming.audioTracks
                    } else {
                        existing.audioTracks
                    },
                    subtitleTracks = if (incoming.subtitleTracks.isNotEmpty()) {
                        incoming.subtitleTracks
                    } else {
                        existing.subtitleTracks
                    },
                    sourceHost = incoming.sourceHost.ifBlank { existing.sourceHost },
                    sourceHint = incoming.sourceHint ?: existing.sourceHint,
                    posterUrl = incoming.posterUrl ?: existing.posterUrl ?: tab.pagePosterUrl,
                    detectedTag = if (incoming.detectedTag != MediaContentTag.AUTO) {
                        incoming.detectedTag
                    } else {
                        existing.detectedTag
                    }
                )
            } else {
                incoming.copy(
                    posterUrl = incoming.posterUrl ?: tab.pagePosterUrl,
                    sourceHint = incoming.sourceHint ?: tab.pageContextHint
                )
            }

            val updatedList = tab.capturedMedia
                .filterNot { it.id == merged.id || it.id in keysToRemove }
                .let { rest ->
                    (rest + merged).sortedWith(
                        compareByDescending<CapturedMediaItem> { it.durationSeconds >= 180L }
                            .thenByDescending { it.hlsVariants.isNotEmpty() }
                            .thenByDescending { it.durationSeconds }
                            .thenByDescending { it.contentLengthBytes }
                    )
                }

            val updatedVariants = if (defaultVariantId != null &&
                !tab.selectedVariantByMediaId.containsKey(merged.id)
            ) {
                tab.selectedVariantByMediaId + (merged.id to defaultVariantId)
            } else {
                tab.selectedVariantByMediaId
            }

            tab.copy(
                capturedMedia = updatedList,
                selectedVariantByMediaId = updatedVariants
            )
        }
    }

    fun openCapturedSheet() {
        _uiState.update { it.copy(isSheetVisible = true) }
    }

    fun dismissCapturedSheet() {
        _uiState.update { it.copy(isSheetVisible = false) }
    }

    fun selectVariant(mediaId: String, variantId: String) {
        val activeId = _uiState.value.activeTabId
        updateTab(activeId) { tab ->
            tab.copy(
                selectedVariantByMediaId = tab.selectedVariantByMediaId + (mediaId to variantId)
            )
        }
    }

    fun downloadCapturedItem(item: CapturedMediaItem, selection: BrowserDownloadSelection) {
        val tab = _uiState.value.activeTab
        val effectiveVariantId = selection.selectedVariantId ?: tab.selectedVariantByMediaId[item.id]
        val variant = item.hlsVariants.firstOrNull { it.id == effectiveVariantId }
            ?: item.hlsVariants.firstOrNull()

        viewModelScope.launch {
            val result = container.downloadRepository.enqueueCapturedMedia(
                item = item,
                selectedVariant = variant,
                selection = selection
            )
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSheetVisible = false) }
                    _snackbarMessages.tryEmit(app.getString(R.string.download_enqueued_snackbar))
                },
                onFailure = { error ->
                    _snackbarMessages.tryEmit(
                        error.message ?: DownloadErrorMapper.userMessage(app, error)
                    )
                }
            )
        }
    }

    private fun normalizePageIdentity(url: String): String {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return ""
        return "${uri.host.orEmpty().lowercase()}${uri.path.orEmpty()}"
    }

    companion object {
        fun normalizeBrowserUrl(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return null
            val lower = trimmed.lowercase()

            if (lower.startsWith("file:") ||
                lower.startsWith("javascript:") ||
                lower.startsWith("content:") ||
                lower.startsWith("data:")
            ) {
                return null
            }

            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                return trimmed
            }

            if (!trimmed.contains(' ') && trimmed.contains('.')) {
                return "https://$trimmed"
            }

            val encoded = runCatching { URLEncoder.encode(trimmed, "UTF-8") }.getOrNull() ?: return null
            return "https://www.google.com/search?q=$encoded"
        }
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BrowserViewModel(application, container) as T
        }
    }
}
