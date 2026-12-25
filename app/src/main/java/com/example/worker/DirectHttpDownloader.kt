package com.example.worker

import android.content.Context
import com.example.browser.HlsPlaylistParser
import com.example.browser.HttpHeadersBundle
import com.example.core.DownloadErrorType
import com.example.core.SystemChecks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale

sealed interface DirectDownloadOutcome {
    data class Completed(val file: File, val totalBytes: Long) : DirectDownloadOutcome
    data class PausedByNetwork(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : DirectDownloadOutcome

    data class PausedByUser(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressPercent: Int
    ) : DirectDownloadOutcome

    data object Cancelled : DirectDownloadOutcome
    data class Failed(val errorType: DownloadErrorType, val detail: String? = null) : DirectDownloadOutcome
}

data class DirectProgressSnapshot(
    val progressPercent: Int,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedText: String,
    val etaSeconds: Long,
    val supportsRange: Boolean
)

class DirectHttpDownloader(
    private val context: Context,
    private val httpClient: OkHttpClient = HlsPlaylistParser.defaultHttpClient(),
    private val hlsParser: HlsPlaylistParser = HlsPlaylistParser(httpClient)
) {

    suspend fun download(
        downloadId: Long,
        url: String,
        extension: String,
        headers: HttpHeadersBundle,
        isStopped: () -> Boolean,
        isPausedRequested: suspend () -> Boolean,
        onProgress: suspend (DirectProgressSnapshot) -> Unit
    ): DirectDownloadOutcome = withContext(Dispatchers.IO) {
        if (SystemChecks.extractValidUrl(url) == null) {
            return@withContext DirectDownloadOutcome.Failed(DownloadErrorType.InvalidUrl)
        }

        val partFile = partialFileFor(context, downloadId, extension)
        partFile.parentFile?.mkdirs()

        // 1. Pre-flight HEAD/Range probe to check Content-Length against device storage
        val probe = hlsParser.probeMedia(url, headers)
        if (probe.httpCode == 401 || probe.httpCode == 403) {
            return@withContext DirectDownloadOutcome.Failed(DownloadErrorType.DrmOrProtected)
        }

        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        var expectedTotalBytes = probe.contentLengthBytes.coerceAtLeast(0L)
        var supportsRange = probe.acceptsRanges

        if (expectedTotalBytes > 0L) {
            val remainingBytes = (expectedTotalBytes - existingBytes).coerceAtLeast(0L)
            val requiredWithBuffer = remainingBytes + STORAGE_SAFETY_BUFFER_BYTES
            if (!SystemChecks.hasEnoughStorage(context, requiredWithBuffer)) {
                return@withContext DirectDownloadOutcome.Failed(DownloadErrorType.StorageFull)
            }
            // If partial file already matches expected size, finish immediately
            if (existingBytes >= expectedTotalBytes) {
                return@withContext DirectDownloadOutcome.Completed(partFile, existingBytes)
            }
        } else if (!SystemChecks.hasEnoughStorage(context)) {
            return@withContext DirectDownloadOutcome.Failed(DownloadErrorType.StorageFull)
        }

        // 2. Build GET request with forwarded WebView headers (User-Agent, Referer, Origin, Cookie) and optional Range
        val requestBuilder = HttpHeaderFormatter.applyToOkHttp(Request.Builder().url(url), headers).apply {
            if (existingBytes > 0L) {
                header("Range", "bytes=$existingBytes-")
            }
        }

        val call = httpClient.newCall(requestBuilder.build())
        try {
            call.execute().use { response ->
                when (response.code) {
                    401, 403 -> {
                        return@withContext DirectDownloadOutcome.Failed(DownloadErrorType.DrmOrProtected)
                    }
                    416 -> {
                        // Range not satisfiable -> reset partial file and retry from 0
                        if (partFile.exists()) partFile.delete()
                        existingBytes = 0L
                        return@withContext DirectDownloadOutcome.PausedByNetwork(0L, expectedTotalBytes, 0)
                    }
                }

                if (!response.isSuccessful) {
                    return@withContext DirectDownloadOutcome.Failed(
                        DownloadErrorType.Unknown,
                        "HTTP ${response.code}"
                    )
                }

                val isPartial = response.code == 206
                if (isPartial) {
                    supportsRange = true
                    val totalFromRange = HlsPlaylistParser.parseTotalFromContentRange(
                        response.header("Content-Range")
                    )
                    if (totalFromRange != null) {
                        expectedTotalBytes = totalFromRange
                    } else {
                        val contentLen = response.body?.contentLength() ?: -1L
                        if (contentLen > 0L) expectedTotalBytes = existingBytes + contentLen
                    }
                } else {
                    // Server ignored Range and sent full 200 OK -> overwrite from byte 0
                    existingBytes = 0L
                    val contentLen = response.body?.contentLength() ?: -1L
                    if (contentLen > 0L) {
                        expectedTotalBytes = contentLen
                    }
                    if (response.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true) {
                        supportsRange = true
                    }
                }

                if (expectedTotalBytes > 0L) {
                    val remaining = (expectedTotalBytes - existingBytes).coerceAtLeast(0L)
                    if (!SystemChecks.hasEnoughStorage(context, remaining + STORAGE_SAFETY_BUFFER_BYTES)) {
                        return@withContext DirectDownloadOutcome.Failed(DownloadErrorType.StorageFull)
                    }
                }

                val body = response.body
                    ?: return@withContext DirectDownloadOutcome.Failed(DownloadErrorType.Unknown)

                val buffer = ByteArray(64 * 1024)
                var totalDownloaded = existingBytes
                var windowBytes = 0L
                var lastEmitMs = System.currentTimeMillis()

                body.byteStream().use { input ->
                    FileOutputStream(partFile, isPartial).use { output ->
                        while (true) {
                            if (isStopped()) {
                                val paused = isPausedRequested()
                                val pct = computePercent(totalDownloaded, expectedTotalBytes)
                                return@withContext if (paused) {
                                    DirectDownloadOutcome.PausedByUser(totalDownloaded, expectedTotalBytes, pct)
                                } else {
                                    DirectDownloadOutcome.Cancelled
                                }
                            }

                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            totalDownloaded += read
                            windowBytes += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastEmitMs
                            if (elapsedMs >= 420L) {
                                val bytesPerSec = (windowBytes * 1000L) / elapsedMs.coerceAtLeast(1L)
                                val speedText = formatSpeed(bytesPerSec)
                                val etaSeconds = if (expectedTotalBytes > 0L && bytesPerSec > 0L) {
                                    ((expectedTotalBytes - totalDownloaded).coerceAtLeast(0L)) / bytesPerSec
                                } else {
                                    -1L
                                }
                                val percent = computePercent(totalDownloaded, expectedTotalBytes)
                                onProgress(
                                    DirectProgressSnapshot(
                                        progressPercent = percent,
                                        downloadedBytes = totalDownloaded,
                                        totalBytes = expectedTotalBytes,
                                        speedText = speedText,
                                        etaSeconds = etaSeconds,
                                        supportsRange = supportsRange
                                    )
                                )
                                windowBytes = 0L
                                lastEmitMs = now
                            }
                        }
                        output.flush()
                    }
                }

                DirectDownloadOutcome.Completed(
                    file = partFile,
                    totalBytes = totalDownloaded
                )
            }
        } catch (e: IOException) {
            val savedBytes = if (partFile.exists()) partFile.length() else existingBytes
            val pct = computePercent(savedBytes, expectedTotalBytes)
            if (isStopped()) {
                val paused = runCatching { isPausedRequested() }.getOrDefault(false)
                return@withContext if (paused) {
                    DirectDownloadOutcome.PausedByUser(savedBytes, expectedTotalBytes, pct)
                } else {
                    DirectDownloadOutcome.Cancelled
                }
            }
            if (!SystemChecks.hasEnoughStorage(context, 25L * 1024L * 1024L)) {
                return@withContext DirectDownloadOutcome.Failed(DownloadErrorType.StorageFull)
            }
            if (e is UnknownHostException ||
                e is SocketTimeoutException ||
                !SystemChecks.isNetworkAvailable(context) ||
                supportsRange
            ) {
                return@withContext DirectDownloadOutcome.PausedByNetwork(
                    downloadedBytes = savedBytes,
                    totalBytes = expectedTotalBytes,
                    progressPercent = pct
                )
            }
            DirectDownloadOutcome.Failed(DownloadErrorType.Unknown, e.message)
        }
    }

    companion object {
        private const val STORAGE_SAFETY_BUFFER_BYTES = 50L * 1024L * 1024L

        fun partialFileFor(context: Context, downloadId: Long, extension: String): File {
            val cleanExt = extension.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.ifBlank { "mp4" }
            val dir = File(context.filesDir, "partial_downloads")
            return File(dir, "job_${downloadId}.$cleanExt")
        }

        fun deletePartialFilesFor(context: Context, downloadId: Long) {
            val dir = File(context.filesDir, "partial_downloads")
            dir.listFiles { file -> file.name.startsWith("job_${downloadId}.") }
                ?.forEach { runCatching { it.delete() } }
        }

        private fun computePercent(downloaded: Long, total: Long): Int {
            if (total <= 0L) return 0
            return ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
        }

        private fun formatSpeed(bytesPerSec: Long): String {
            if (bytesPerSec <= 0L) return ""
            val kb = bytesPerSec / 1024.0
            val mb = kb / 1024.0
            return when {
                mb >= 1.0 -> String.format(Locale.US, "%.2f MB/sn", mb)
                kb >= 1.0 -> String.format(Locale.US, "%.0f KB/sn", kb)
                else -> "$bytesPerSec B/sn"
            }
        }
    }
}
