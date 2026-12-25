package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.StatFs
import java.io.File
import java.net.URI
import java.util.Locale

object SystemChecks {

    private const val MIN_REQUIRED_STORAGE_BYTES = 150L * 1024L * 1024L // 150 MB safety buffer

    private val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)

    fun extractValidUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val candidate = urlRegex.find(rawText.trim())?.value?.trimEnd('.', ',', ';', ')', ']', '"', '\'')
            ?: rawText.trim()
        return try {
            val uri = URI(candidate)
            val scheme = uri.scheme?.lowercase(Locale.ROOT)
            val host = uri.host
            if ((scheme == "http" || scheme == "https") && !host.isNullOrBlank() && host.contains('.')) {
                candidate
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun hasEnoughStorage(context: Context, requiredBytes: Long = MIN_REQUIRED_STORAGE_BYTES): Boolean {
        val cacheFree = availableBytes(context.cacheDir)
        val externalDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val externalFree = availableBytes(externalDir)
        val minFree = minOf(cacheFree, externalFree)
        return minFree >= requiredBytes
    }

    fun availableStorageBytes(context: Context): Long {
        val externalDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val free = availableBytes(externalDir)
        return if (free == Long.MAX_VALUE) 0L else free.coerceAtLeast(0L)
    }

    /**
     * Maps user-facing boost percentage (100%..200%) to LoudnessEnhancer millibels (0..1500 mB = +15 dB).
     */
    fun boostGainMillibels(boostPercent: Int): Int {
        val clamped = boostPercent.coerceIn(100, 200)
        return ((clamped - 100) * 15)
    }

    /**
     * Returns true when a saved playback position is meaningful enough to resume from
     * (at least 3s in, and not within the final 5s of the media).
     */
    fun shouldResumePlayback(positionMs: Long, durationMs: Long): Boolean {
        if (positionMs < 3_000L) return false
        if (durationMs > 0L && positionMs >= (durationMs - 5_000L)) return false
        return true
    }

    enum class HistoryDateGroup {
        TODAY,
        YESTERDAY,
        THIS_WEEK,
        OLDER
    }

    fun dateGroupFor(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): HistoryDateGroup {
        val calNow = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val startOfToday = calNow.timeInMillis
        val startOfYesterday = startOfToday - 86_400_000L
        val startOfWeek = startOfToday - (6L * 86_400_000L)
        return when {
            timestampMillis >= startOfToday -> HistoryDateGroup.TODAY
            timestampMillis >= startOfYesterday -> HistoryDateGroup.YESTERDAY
            timestampMillis >= startOfWeek -> HistoryDateGroup.THIS_WEEK
            else -> HistoryDateGroup.OLDER
        }
    }

    private fun availableBytes(dir: File): Long {
        return try {
            if (!dir.exists()) dir.mkdirs()
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
    }

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0L) return "--:--"
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, secs)
        }
    }

    fun formatBytes(bytes: Long, approximate: Boolean = false): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        val formatted = when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
        return if (approximate) "~$formatted" else formatted
    }

    fun formatEta(etaSeconds: Long): String {
        if (etaSeconds <= 0L) return ""
        val hours = etaSeconds / 3600
        val minutes = (etaSeconds % 3600) / 60
        val secs = etaSeconds % 60
        return when {
            hours > 0 -> "${hours}sa ${minutes}dk"
            minutes > 0 -> "${minutes}dk ${secs}sn"
            else -> "${secs}sn"
        }
    }

    fun sanitizeFileName(rawTitle: String): String {
        val cleaned = rawTitle
            .replace("..", " ")
            .replace(Regex("""[\\/:*?"<>|\r\n\t]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimStart('.')
            .take(80)
            .trim()
        return cleaned.ifBlank { "ArsivIndir_${System.currentTimeMillis()}" }
    }

    fun sanitizeHeaderValue(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.replace("\r", "").replace("\n", "").trim()
        return cleaned.takeIf { it.isNotEmpty() }
    }

    fun resolveUniqueFileName(
        baseName: String,
        extension: String,
        existingNames: Set<String>
    ): String {
        val cleanBase = sanitizeFileName(baseName)
        val cleanExt = extension.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.ifBlank { "mp4" }
        val normalizedExisting = existingNames.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
        val initial = "$cleanBase.$cleanExt"
        if (initial.lowercase(Locale.ROOT) !in normalizedExisting) {
            return initial
        }
        var counter = 1
        while (counter < 10_000) {
            val candidate = "$cleanBase($counter).$cleanExt"
            if (candidate.lowercase(Locale.ROOT) !in normalizedExisting) {
                return candidate
            }
            counter++
        }
        return "${cleanBase}_${System.currentTimeMillis()}.$cleanExt"
    }
}
