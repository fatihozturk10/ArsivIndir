package com.example.worker

import com.example.data.DownloadStatus
import java.util.Locale
import kotlin.math.roundToLong

data class ParsedProgressLine(
    val status: DownloadStatus,
    val speedText: String,
    val totalBytes: Long = -1L
)

object DownloadProgressParser {

    private val speedRegex = Regex("""at\s+([0-9]+(?:\.[0-9]+)?\s*[KMGTP]?i?B/s)""", RegexOption.IGNORE_CASE)
    private val totalSizeRegex = Regex(
        """of\s+~?\s*([0-9]+(?:\.[0-9]+)?)\s*(GiB|MiB|KiB|GB|MB|KB|B)""",
        RegexOption.IGNORE_CASE
    )

    fun parseLine(line: String?, currentSpeed: String): ParsedProgressLine {
        if (line.isNullOrBlank()) {
            return ParsedProgressLine(DownloadStatus.DOWNLOADING, currentSpeed)
        }

        val lower = line.lowercase(Locale.ROOT)
        val status = when {
            lower.contains("[merger]") ||
                lower.contains("[extractaudio]") ||
                lower.contains("[ffmpeg]") ||
                lower.contains("merging formats") ||
                lower.contains("post-process") -> DownloadStatus.PROCESSING
            else -> DownloadStatus.DOWNLOADING
        }

        val rawSpeed = speedRegex.find(line)?.groupValues?.getOrNull(1)?.trim()
        val formattedSpeed = when {
            rawSpeed == null -> currentSpeed
            rawSpeed.endsWith("GiB/s", ignoreCase = true) ->
                rawSpeed.dropLast(5).trim() + " GB/sn"
            rawSpeed.endsWith("MiB/s", ignoreCase = true) ->
                rawSpeed.dropLast(5).trim() + " MB/sn"
            rawSpeed.endsWith("KiB/s", ignoreCase = true) ->
                rawSpeed.dropLast(5).trim() + " KB/sn"
            rawSpeed.endsWith("/s", ignoreCase = true) ->
                rawSpeed.dropLast(2).trim() + "/sn"
            else -> rawSpeed
        }

        val totalMatch = totalSizeRegex.find(line)
        val parsedTotalBytes = if (totalMatch != null) {
            val number = totalMatch.groupValues.getOrNull(1)?.toDoubleOrNull()
            val unit = totalMatch.groupValues.getOrNull(2).orEmpty()
            if (number != null && number > 0.0) parseSizeToBytes(number, unit) else -1L
        } else {
            -1L
        }

        return ParsedProgressLine(
            status = status,
            speedText = if (status == DownloadStatus.PROCESSING) "" else formattedSpeed,
            totalBytes = parsedTotalBytes
        )
    }

    fun parseSizeToBytes(value: Double, unit: String): Long {
        val multiplier = when (unit.lowercase(Locale.ROOT)) {
            "gib", "gb" -> 1024.0 * 1024.0 * 1024.0
            "mib", "mb" -> 1024.0 * 1024.0
            "kib", "kb" -> 1024.0
            else -> 1.0
        }
        return (value * multiplier).roundToLong().coerceAtLeast(0L)
    }
}
