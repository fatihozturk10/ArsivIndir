package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.R
import com.example.core.AnalyzeUiState
import com.example.core.AudioFormatPreference
import com.example.core.DownloadErrorMapper
import com.example.core.DownloadErrorType
import com.example.core.EngineInitState
import com.example.core.MediaDownloadType
import com.example.core.SystemChecks
import com.example.core.TypedDownloadException
import com.example.core.VideoQualityPreference
import com.example.core.YtDlpUpdateResult
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.data.UserSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DownloadModeTab {
    VIDEO,
    AUDIO
}

enum class DownloadManagerTab {
    ALL,
    IN_PROGRESS,
    COMPLETED,
    FAILED
}

class MainViewModel(
    private val app: Application,
    private val container: AppContainer
) : AndroidViewModel(app) {

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _analyzeState = MutableStateFlow<AnalyzeUiState>(AnalyzeUiState.Idle)
    val analyzeState: StateFlow<AnalyzeUiState> = _analyzeState.asStateFlow()

    private val _selectedMode = MutableStateFlow(DownloadModeTab.VIDEO)
    val selectedMode: StateFlow<DownloadModeTab> = _selectedMode.asStateFlow()

    private val _selectedQualityId = MutableStateFlow<String?>(null)
    val selectedQualityId: StateFlow<String?> = _selectedQualityId.asStateFlow()

    private val _selectedAudioFormat = MutableStateFlow(AudioFormatPreference.M4A)
    val selectedAudioFormat: StateFlow<AudioFormatPreference> = _selectedAudioFormat.asStateFlow()

    private val _customFilename = MutableStateFlow("")
    val customFilename: StateFlow<String> = _customFilename.asStateFlow()

    private val _downloadSubtitles = MutableStateFlow(false)
    val downloadSubtitles: StateFlow<Boolean> = _downloadSubtitles.asStateFlow()

    private val _detectedClipboardUrl = MutableStateFlow<String?>(null)
    val detectedClipboardUrl: StateFlow<String?> = _detectedClipboardUrl.asStateFlow()

    private var lastDismissedClipboardUrl: String? = null

    private val _previewDownloadId = MutableStateFlow<Long?>(null)

    private val _isAnalysisSheetOpen = MutableStateFlow(false)
    val isAnalysisSheetOpen: StateFlow<Boolean> = _isAnalysisSheetOpen.asStateFlow()

    private val _historyQuery = MutableStateFlow("")
    val historyQuery: StateFlow<String> = _historyQuery.asStateFlow()

    private val _selectedHistoryTab = MutableStateFlow(DownloadManagerTab.ALL)
    val selectedHistoryTab: StateFlow<DownloadManagerTab> = _selectedHistoryTab.asStateFlow()

    private val _pendingDeletionIds = MutableStateFlow<Set<Long>>(emptySet())
    val pendingDeletionIds: StateFlow<Set<Long>> = _pendingDeletionIds.asStateFlow()

    private val _isUpdatingYtDlp = MutableStateFlow(false)
    val isUpdatingYtDlp: StateFlow<Boolean> = _isUpdatingYtDlp.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val engineState: StateFlow<EngineInitState> = container.engineInitializer.state

    val settings: StateFlow<UserSettings> = container.settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserSettings()
        )

    val activeDownloads: StateFlow<List<DownloadEntity>> = container.downloadRepository.activeDownloads
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val allDownloads: StateFlow<List<DownloadEntity>> = container.downloadRepository.allDownloads
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val recentArchivedDownloads: StateFlow<List<DownloadEntity>> = combine(
        allDownloads,
        _pendingDeletionIds
    ) { items, pending ->
        items.asSequence()
            .filter { it.downloadStatus() == DownloadStatus.COMPLETED && it.id !in pending }
            .take(5)
            .toList()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val previewDownload: StateFlow<DownloadEntity?> = combine(
        allDownloads,
        _previewDownloadId,
        _analyzeState
    ) { downloads, trackedId, analyze ->
        val successInfo = (analyze as? AnalyzeUiState.Success)?.mediaInfo ?: return@combine null
        if (trackedId != null) {
            downloads.firstOrNull { it.id == trackedId }
        } else {
            downloads.firstOrNull { it.sourceUrl == successInfo.sourceUrl && it.downloadStatus().isInProgressTab }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    val filteredHistory: StateFlow<List<DownloadEntity>> = combine(
        allDownloads,
        _historyQuery,
        _selectedHistoryTab
    ) { items, query, tab ->
        val trimmedQuery = query.trim().lowercase()
        items.filter { item ->
            val status = item.downloadStatus()
            val matchesTab = when (tab) {
                DownloadManagerTab.ALL -> true
                DownloadManagerTab.IN_PROGRESS -> status.isInProgressTab
                DownloadManagerTab.COMPLETED -> status == DownloadStatus.COMPLETED
                DownloadManagerTab.FAILED -> status.isFailedTab
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                item.title.lowercase().contains(trimmedQuery) ||
                item.uploader.lowercase().contains(trimmedQuery) ||
                item.qualityLabel.lowercase().contains(trimmedQuery)
            matchesTab && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private var analyzeJob: Job? = null

    init {
        viewModelScope.launch {
            container.settingsRepository.settingsFlow.collect { userSettings ->
                _selectedAudioFormat.value = userSettings.defaultAudioFormat
            }
        }
    }

    fun onUrlChanged(value: String) {
        _urlInput.value = value
        if (_analyzeState.value is AnalyzeUiState.Error) {
            _analyzeState.value = AnalyzeUiState.Idle
        }
    }

    fun onClearUrl() {
        analyzeJob?.cancel()
        _urlInput.value = ""
        _customFilename.value = ""
        _analyzeState.value = AnalyzeUiState.Idle
        _isAnalysisSheetOpen.value = false
        _selectedQualityId.value = null
        _previewDownloadId.value = null
    }

    fun dismissAnalysisSheet() {
        _isAnalysisSheetOpen.value = false
    }

    fun reopenAnalysisSheet() {
        if (_analyzeState.value is AnalyzeUiState.Success) {
            _isAnalysisSheetOpen.value = true
        }
    }

    fun onCustomFilenameChanged(value: String) {
        _customFilename.value = value
    }

    fun toggleDownloadSubtitles() {
        _downloadSubtitles.update { !it }
    }

    fun checkClipboardCandidate(rawClipboard: String?) {
        if (!settings.value.autoDetectClipboard) {
            _detectedClipboardUrl.value = null
            return
        }
        val extracted = SystemChecks.extractValidUrl(rawClipboard.orEmpty())
        if (extracted.isNullOrBlank()) {
            _detectedClipboardUrl.value = null
            return
        }
        if (extracted == _urlInput.value.trim() || extracted == lastDismissedClipboardUrl) {
            return
        }
        _detectedClipboardUrl.value = extracted
    }

    fun acceptDetectedClipboardUrl() {
        val url = _detectedClipboardUrl.value ?: return
        lastDismissedClipboardUrl = url
        _detectedClipboardUrl.value = null
        _urlInput.value = url
        analyzeCurrentUrl()
    }

    fun dismissDetectedClipboardUrl() {
        lastDismissedClipboardUrl = _detectedClipboardUrl.value
        _detectedClipboardUrl.value = null
    }

    fun onPasteFromClipboard(rawClipboard: String?): Boolean {
        if (rawClipboard.isNullOrBlank()) {
            emitMessage(app.getString(R.string.clipboard_empty_snackbar))
            return false
        }
        val extracted = SystemChecks.extractValidUrl(rawClipboard) ?: rawClipboard.trim()
        lastDismissedClipboardUrl = extracted
        _detectedClipboardUrl.value = null
        _urlInput.value = extracted
        if (SystemChecks.extractValidUrl(extracted) != null) {
            analyzeCurrentUrl()
        }
        return true
    }

    fun onSharedTextReceived(sharedText: String) {
        val extracted = SystemChecks.extractValidUrl(sharedText) ?: sharedText.trim()
        lastDismissedClipboardUrl = extracted
        _detectedClipboardUrl.value = null
        _urlInput.value = extracted
        emitMessage(app.getString(R.string.shared_link_received))
        analyzeCurrentUrl()
    }

    fun analyzeCurrentUrl() {
        val raw = _urlInput.value
        analyzeJob?.cancel()
        _previewDownloadId.value = null
        analyzeJob = viewModelScope.launch {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) {
                val err = DownloadErrorType.EmptyUrl
                _isAnalysisSheetOpen.value = false
                _analyzeState.value = AnalyzeUiState.Error(err, DownloadErrorMapper.userMessage(app, err))
                return@launch
            }
            if (trimmed.startsWith("blob:", ignoreCase = true) ||
                trimmed.startsWith("mediasource:", ignoreCase = true)
            ) {
                val err = DownloadErrorType.DrmOrProtected
                _isAnalysisSheetOpen.value = false
                _analyzeState.value = AnalyzeUiState.Error(err, app.getString(R.string.browser_drm_warning))
                return@launch
            }

            val extracted = SystemChecks.extractValidUrl(trimmed)
            if (extracted == null) {
                val err = DownloadErrorType.InvalidUrl
                _isAnalysisSheetOpen.value = false
                _analyzeState.value = AnalyzeUiState.Error(err, DownloadErrorMapper.userMessage(app, err))
                return@launch
            }

            _urlInput.value = extracted
            _analyzeState.value = AnalyzeUiState.Loading(extracted)

            val result = container.downloadRepository.analyzeUrl(extracted)
            result.fold(
                onSuccess = { mediaInfo ->
                    val preferredQuality = settings.value.defaultVideoQuality
                        .pickBestMatching(mediaInfo.videoQualities)
                    _selectedQualityId.value = preferredQuality?.id
                        ?: mediaInfo.videoQualities.firstOrNull()?.id
                    _customFilename.value = mediaInfo.title
                    _analyzeState.value = AnalyzeUiState.Success(mediaInfo)
                    _isAnalysisSheetOpen.value = true
                },
                onFailure = { throwable ->
                    val errorType = if (throwable is TypedDownloadException) {
                        throwable.errorType
                    } else {
                        DownloadErrorMapper.classify(throwable, app)
                    }
                    _isAnalysisSheetOpen.value = false
                    _analyzeState.value = AnalyzeUiState.Error(
                        errorType = errorType,
                        message = DownloadErrorMapper.userMessage(app, errorType)
                    )
                }
            )
        }
    }

    fun selectDownloadMode(mode: DownloadModeTab) {
        _selectedMode.value = mode
        if (previewDownload.value?.downloadStatus()?.isActive != true) {
            _previewDownloadId.value = null
        }
    }

    fun selectVideoQuality(qualityId: String) {
        _selectedQualityId.value = qualityId
        if (previewDownload.value?.downloadStatus()?.isActive != true) {
            _previewDownloadId.value = null
        }
    }

    fun selectAudioFormat(format: AudioFormatPreference) {
        _selectedAudioFormat.value = format
        if (previewDownload.value?.downloadStatus()?.isActive != true) {
            _previewDownloadId.value = null
        }
    }

    fun startSelectedDownload() {
        val currentState = _analyzeState.value as? AnalyzeUiState.Success ?: return
        val mediaInfo = currentState.mediaInfo
        val mode = _selectedMode.value

        val (mediaType, chosenQuality) = when (mode) {
            DownloadModeTab.VIDEO -> {
                val quality = mediaInfo.videoQualities.firstOrNull { it.id == _selectedQualityId.value }
                    ?: mediaInfo.videoQualities.firstOrNull()
                MediaDownloadType.VIDEO_MP4 to quality
            }
            DownloadModeTab.AUDIO -> {
                _selectedAudioFormat.value.mediaType to null
            }
        }

        val customTitle = _customFilename.value.trim().takeIf { it.isNotEmpty() }
        val wantsSubtitles = mode == DownloadModeTab.VIDEO && _downloadSubtitles.value

        viewModelScope.launch {
            val result = container.downloadRepository.enqueueDownload(
                mediaInfo = mediaInfo,
                mediaType = mediaType,
                selectedQuality = chosenQuality,
                customTitle = customTitle,
                downloadSubtitles = wantsSubtitles
            )
            result.fold(
                onSuccess = { downloadId ->
                    _previewDownloadId.value = downloadId
                    emitMessage(app.getString(R.string.download_enqueued_snackbar))
                },
                onFailure = { error ->
                    emitMessage(
                        error.message ?: DownloadErrorMapper.userMessage(app, error)
                    )
                }
            )
        }
    }

    fun pauseDownload(item: DownloadEntity) {
        viewModelScope.launch {
            container.downloadRepository.pauseDownload(item)
        }
    }

    fun resumeDownload(item: DownloadEntity) {
        viewModelScope.launch {
            val result = container.downloadRepository.resumeDownload(item)
            result.onFailure { error ->
                emitMessage(error.message ?: DownloadErrorMapper.userMessage(app, error))
            }
        }
    }

    fun cancelDownload(item: DownloadEntity) {
        viewModelScope.launch {
            container.downloadRepository.cancelDownload(item)
        }
    }

    fun retryDownload(item: DownloadEntity) {
        viewModelScope.launch {
            val result = container.downloadRepository.retryDownload(item)
            result.onFailure { error ->
                emitMessage(error.message ?: DownloadErrorMapper.userMessage(app, error))
            }
        }
    }

    fun stageSoftDelete(itemId: Long) {
        _pendingDeletionIds.update { it + itemId }
    }

    fun undoSoftDelete(itemId: Long) {
        _pendingDeletionIds.update { it - itemId }
    }

    fun commitSoftDelete(item: DownloadEntity) {
        if (!_pendingDeletionIds.value.contains(item.id)) return
        viewModelScope.launch {
            container.downloadRepository.deleteRecord(item, deleteFileToo = false)
            _pendingDeletionIds.update { it - item.id }
        }
    }

    fun deleteRecord(item: DownloadEntity, deleteFileToo: Boolean) {
        viewModelScope.launch {
            container.downloadRepository.deleteRecord(item, deleteFileToo)
            _pendingDeletionIds.update { it - item.id }
        }
    }

    fun deleteMultipleDownloads(items: List<DownloadEntity>, deleteFilesToo: Boolean = true) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val freedBytes = container.downloadRepository.deleteMultipleRecords(items, deleteFilesToo)
            val ids = items.map { it.id }.toSet()
            _pendingDeletionIds.update { it - ids }
            val formattedFreed = SystemChecks.formatBytes(freedBytes).ifBlank { "0 MB" }
            emitMessage(
                app.getString(R.string.storage_cleanup_deleted_snackbar, items.size, formattedFreed)
            )
        }
    }

    fun savePlaybackPosition(downloadId: Long, positionMs: Long) {
        viewModelScope.launch {
            container.downloadRepository.updatePlaybackPosition(downloadId, positionMs)
        }
    }

    fun onHistoryQueryChanged(query: String) {
        _historyQuery.value = query
    }

    fun onHistoryTabSelected(tab: DownloadManagerTab) {
        _selectedHistoryTab.value = tab
    }

    fun setDefaultAudioFormat(format: AudioFormatPreference) {
        viewModelScope.launch {
            container.settingsRepository.setDefaultAudioFormat(format)
        }
    }

    fun setDefaultVideoQuality(quality: VideoQualityPreference) {
        viewModelScope.launch {
            container.settingsRepository.setDefaultVideoQuality(quality)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setNotificationsEnabled(enabled)
        }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setReduceMotion(enabled)
        }
    }

    fun setAutoDetectClipboard(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setAutoDetectClipboard(enabled)
            if (!enabled) {
                _detectedClipboardUrl.value = null
            }
        }
    }

    fun setAdBlockerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setAdBlockerEnabled(enabled)
        }
    }

    fun retryEngineInit() {
        viewModelScope.launch {
            if (container.engineInitializer.ensureInitialized()) {
                val version = container.engineInitializer.readInstalledVersion()
                container.settingsRepository.updateCachedVersion(version)
            }
        }
    }

    fun updateYtDlpStable() {
        if (_isUpdatingYtDlp.value) return
        viewModelScope.launch {
            _isUpdatingYtDlp.value = true
            try {
                val (result, version) = container.engineInitializer.updateStableChannel()
                when (result) {
                    YtDlpUpdateResult.UPDATED -> {
                        container.settingsRepository.recordYtDlpCheck(version)
                        emitMessage(app.getString(R.string.settings_update_success))
                    }
                    YtDlpUpdateResult.ALREADY_UP_TO_DATE -> {
                        container.settingsRepository.recordYtDlpCheck(version)
                        emitMessage(app.getString(R.string.settings_update_already_latest))
                    }
                    YtDlpUpdateResult.NO_INTERNET -> {
                        emitMessage(app.getString(R.string.error_no_internet))
                    }
                    YtDlpUpdateResult.FAILED -> {
                        emitMessage(app.getString(R.string.settings_update_failed))
                    }
                }
            } finally {
                _isUpdatingYtDlp.value = false
            }
        }
    }

    fun emitMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(application, container) as T
        }
    }
}
