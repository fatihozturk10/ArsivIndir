package com.example.core

import com.example.browser.HttpHeadersBundle

enum class MediaDownloadType(
    val displayBadge: String,
    val extension: String,
    val mimeType: String,
    val isAudio: Boolean
) {
    VIDEO_MP4(
        displayBadge = "MP4",
        extension = "mp4",
        mimeType = "video/mp4",
        isAudio = false
    ),
    AUDIO_M4A(
        displayBadge = "M4A",
        extension = "m4a",
        mimeType = "audio/mp4",
        isAudio = true
    ),
    AUDIO_MP3(
        displayBadge = "MP3",
        extension = "mp3",
        mimeType = "audio/mpeg",
        isAudio = true
    )
}

enum class AudioFormatPreference(val mediaType: MediaDownloadType) {
    M4A(MediaDownloadType.AUDIO_M4A),
    MP3(MediaDownloadType.AUDIO_MP3)
}

enum class VideoQualityPreference(val maxHeight: Int?, val label: String) {
    BEST(null, "En İyi"),
    P1080(1080, "1080p"),
    P720(720, "720p"),
    P480(480, "480p");

    fun pickBestMatching(options: List<VideoQualityOption>): VideoQualityOption? {
        if (options.isEmpty()) return null
        val target = maxHeight ?: return options.firstOrNull()
        return options.firstOrNull { it.height in 1..target }
            ?: options.minByOrNull { kotlin.math.abs(it.height - target) }
            ?: options.firstOrNull()
    }
}

data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int,
    val fps: Int?,
    val estimatedSizeBytes: Long,
    val formatSelector: String,
    val directStreamUrl: String? = null
)

data class MediaInfo(
    val sourceUrl: String,
    val title: String,
    val uploader: String,
    val extractor: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val videoQualities: List<VideoQualityOption>,
    val estimatedAudioBytes: Long,
    val isDirectHttp: Boolean = false,
    val httpHeaders: HttpHeadersBundle = HttpHeadersBundle()
)

sealed interface AnalyzeUiState {
    data object Idle : AnalyzeUiState
    data class Loading(val url: String) : AnalyzeUiState
    data class Success(val mediaInfo: MediaInfo) : AnalyzeUiState
    data class Error(
        val errorType: DownloadErrorType,
        val message: String
    ) : AnalyzeUiState
}
