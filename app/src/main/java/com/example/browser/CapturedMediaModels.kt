package com.example.browser

data class HttpHeadersBundle(
    val userAgent: String? = null,
    val referer: String? = null,
    val origin: String? = null,
    val cookie: String? = null,
    val extraHeaders: Map<String, String> = emptyMap()
) {
    fun toHeaderMap(): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        extraHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) result[k] = v
        }
        userAgent?.takeIf { it.isNotBlank() }?.let { result["User-Agent"] = it }
        referer?.takeIf { it.isNotBlank() }?.let { result["Referer"] = it }
        origin?.takeIf { it.isNotBlank() }?.let { result["Origin"] = it }
        cookie?.takeIf { it.isNotBlank() }?.let { result["Cookie"] = it }
        return result
    }
}

enum class CapturedMediaFormat(
    val badge: String,
    val extension: String,
    val isDirectFile: Boolean
) {
    MP4(badge = "MP4", extension = "mp4", isDirectFile = true),
    WEBM(badge = "WEBM", extension = "webm", isDirectFile = true),
    MOV(badge = "MOV", extension = "mov", isDirectFile = true),
    HLS(badge = "HLS", extension = "mp4", isDirectFile = false),
    DASH(badge = "DASH", extension = "mp4", isDirectFile = false),
    VIDEO(badge = "VIDEO", extension = "mp4", isDirectFile = true)
}

enum class MediaContentTag(
    val displayLabel: String,
    val fileSuffix: String
) {
    AUTO(displayLabel = "Otomatik", fileSuffix = ""),
    TR_DUBLAJ(displayLabel = "Türkçe Dublaj", fileSuffix = "Türkçe Dublaj"),
    TR_ALTYAZI(displayLabel = "Türkçe Altyazılı", fileSuffix = "Türkçe Altyazılı"),
    DUAL_AUDIO(displayLabel = "Çift Ses", fileSuffix = "Çift Ses"),
    ORIGINAL(displayLabel = "Orijinal", fileSuffix = "Orijinal")
}

data class HlsQualityVariant(
    val id: String,
    val label: String,
    val height: Int,
    val bandwidthBps: Long,
    val streamUrl: String,
    val estimatedSizeBytes: Long = 0L,
    val durationSeconds: Long = 0L,
    val audioGroupId: String? = null
)

data class HlsAudioTrack(
    val id: String,
    val label: String,
    val language: String? = null,
    val groupId: String = "",
    val streamUrl: String? = null,
    val isDefault: Boolean = false
)

data class CapturedSubtitleTrack(
    val id: String,
    val label: String,
    val language: String? = null,
    val url: String,
    val format: String = "vtt"
)

data class BrowserDownloadSelection(
    val customTitle: String? = null,
    val selectedVariantId: String? = null,
    val fallbackMaxHeight: Int? = null,
    val audioOnly: Boolean = false,
    val selectedAudioTrackId: String? = null,
    val selectedSubtitleTrack: CapturedSubtitleTrack? = null,
    val autoSubtitles: Boolean = false,
    val contentTag: MediaContentTag = MediaContentTag.AUTO
)

data class CapturedMediaItem(
    val id: String,
    val url: String,
    val title: String,
    val format: CapturedMediaFormat,
    val mimeType: String? = null,
    val resolutionLabel: String? = null,
    val contentLengthBytes: Long = -1L,
    val isEstimatedSize: Boolean = false,
    val durationSeconds: Long = 0L,
    val headers: HttpHeadersBundle = HttpHeadersBundle(),
    val hlsVariants: List<HlsQualityVariant> = emptyList(),
    val audioTracks: List<HlsAudioTrack> = emptyList(),
    val subtitleTracks: List<CapturedSubtitleTrack> = emptyList(),
    val sourceHost: String = "",
    val sourceHint: String? = null,
    val posterUrl: String? = null,
    val detectedTag: MediaContentTag = MediaContentTag.AUTO,
    val isDrmOrBlocked: Boolean = false,
    val drmReason: String? = null,
    val detectedAt: Long = System.currentTimeMillis()
)

data class BrowserBookmark(
    val url: String,
    val title: String,
    val savedAt: Long = System.currentTimeMillis()
)

data class BrowserTab(
    val id: String,
    val addressInput: String = BrowserUiState.DEFAULT_HOME_URL,
    val currentUrl: String = BrowserUiState.DEFAULT_HOME_URL,
    val pageTitle: String = "",
    val pagePosterUrl: String? = null,
    val pageContextHint: String? = null,
    val isLoading: Boolean = false,
    val loadProgress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val capturedMedia: List<CapturedMediaItem> = emptyList(),
    val capturedSubtitles: List<CapturedSubtitleTrack> = emptyList(),
    val drmWarningMessage: String? = null,
    val selectedVariantByMediaId: Map<String, String> = emptyMap(),
    val blockedAdsCount: Int = 0
) {
    val downloadableCount: Int
        get() = capturedMedia.count { !it.isDrmOrBlocked }
}

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab(id = INITIAL_TAB_ID)),
    val activeTabId: String = INITIAL_TAB_ID,
    val adBlockerEnabled: Boolean = true,
    val bookmarks: List<BrowserBookmark> = emptyList(),
    val isSheetVisible: Boolean = false,
    val isTabsSheetVisible: Boolean = false,
    val isBookmarksSheetVisible: Boolean = false
) {
    val activeTab: BrowserTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    val addressInput: String get() = activeTab.addressInput
    val currentUrl: String get() = activeTab.currentUrl
    val pageTitle: String get() = activeTab.pageTitle
    val isLoading: Boolean get() = activeTab.isLoading
    val loadProgress: Int get() = activeTab.loadProgress
    val canGoBack: Boolean get() = activeTab.canGoBack
    val canGoForward: Boolean get() = activeTab.canGoForward
    val capturedMedia: List<CapturedMediaItem> get() = activeTab.capturedMedia
    val capturedSubtitles: List<CapturedSubtitleTrack> get() = activeTab.capturedSubtitles
    val drmWarningMessage: String? get() = activeTab.drmWarningMessage
    val selectedVariantByMediaId: Map<String, String> get() = activeTab.selectedVariantByMediaId
    val downloadableCount: Int get() = activeTab.downloadableCount
    val blockedAdsCount: Int get() = activeTab.blockedAdsCount
    val isCurrentPageBookmarked: Boolean
        get() = currentUrl.isNotBlank() && bookmarks.any { it.url.equals(currentUrl, ignoreCase = true) }

    companion object {
        const val INITIAL_TAB_ID: String = "tab_1"
        const val DEFAULT_HOME_URL: String = "https://www.google.com"
    }
}
