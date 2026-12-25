package com.example.core

import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface EngineInitState {
    data object Initializing : EngineInitState
    data class Ready(val ytDlpVersion: String) : EngineInitState
    data class Failed(val errorMessage: String) : EngineInitState
}

enum class YtDlpUpdateResult {
    UPDATED,
    ALREADY_UP_TO_DATE,
    NO_INTERNET,
    FAILED
}

class EngineInitializer(private val appContext: Context) {

    private val mutex = Mutex()
    private val _state = MutableStateFlow<EngineInitState>(EngineInitState.Initializing)
    val state: StateFlow<EngineInitState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    suspend fun ensureInitialized(): Boolean {
        if (initialized) return true
        return mutex.withLock {
            if (initialized) return@withLock true
            withContext(Dispatchers.IO) {
                try {
                    _state.value = EngineInitState.Initializing
                    YoutubeDL.getInstance().init(appContext)
                    FFmpeg.getInstance().init(appContext)
                    val version = readInstalledVersion()
                    initialized = true
                    _state.value = EngineInitState.Ready(version)
                    true
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to initialize yt-dlp / FFmpeg", e)
                    _state.value = EngineInitState.Failed(
                        DownloadErrorMapper.userMessage(appContext, DownloadErrorType.EngineNotReady)
                    )
                    false
                }
            }
        }
    }

    suspend fun readInstalledVersion(): String = withContext(Dispatchers.IO) {
        try {
            YoutubeDL.getInstance().version(appContext)?.trim()?.ifBlank { UNKNOWN_VERSION }
                ?: UNKNOWN_VERSION
        } catch (_: Exception) {
            UNKNOWN_VERSION
        }
    }

    suspend fun updateStableChannel(): Pair<YtDlpUpdateResult, String> = withContext(Dispatchers.IO) {
        if (!SystemChecks.isNetworkAvailable(appContext)) {
            return@withContext YtDlpUpdateResult.NO_INTERNET to readInstalledVersion()
        }
        if (!ensureInitialized()) {
            return@withContext YtDlpUpdateResult.FAILED to UNKNOWN_VERSION
        }
        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                appContext,
                YoutubeDL.UpdateChannel._STABLE
            )
            val newVersion = readInstalledVersion()
            _state.value = EngineInitState.Ready(newVersion)
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> YtDlpUpdateResult.UPDATED to newVersion
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE ->
                    YtDlpUpdateResult.ALREADY_UP_TO_DATE to newVersion
                null -> YtDlpUpdateResult.FAILED to newVersion
            }
        } catch (e: Exception) {
            Log.e(TAG, "yt-dlp stable update failed", e)
            YtDlpUpdateResult.FAILED to readInstalledVersion()
        }
    }

    companion object {
        private const val TAG = "EngineInitializer"
        const val UNKNOWN_VERSION = "Bilinmiyor"
    }
}
