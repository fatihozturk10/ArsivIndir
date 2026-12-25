package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.core.MediaDownloadType
import com.example.core.SystemChecks
import java.io.File
import java.io.IOException

data class ExportedMedia(
    val uriString: String,
    val displayName: String,
    val fileSizeBytes: Long
)

object MediaStoreExporter {

    private const val SUBFOLDER_NAME = "ArsivIndir"

    @Throws(IOException::class)
    fun exportToDownloads(
        context: Context,
        sourceFile: File,
        desiredTitle: String,
        mediaType: MediaDownloadType
    ): ExportedMedia {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            throw IOException("İndirilen geçici dosya bulunamadı.")
        }

        val actualExtension = sourceFile.extension.lowercase().ifBlank { mediaType.extension }
        val mimeType = when (actualExtension) {
            "mp4" -> "video/mp4"
            "m4a" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            "webm" -> if (mediaType.isAudio) "audio/webm" else "video/webm"
            "mov" -> "video/quicktime"
            else -> mediaType.mimeType
        }
        val baseName = SystemChecks.sanitizeFileName(desiredTitle)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportViaMediaStoreQPlus(context, sourceFile, baseName, actualExtension, mimeType)
        } else {
            exportViaAppDownloadsLegacy(context, sourceFile, baseName, actualExtension)
        }
    }

    @Throws(IOException::class)
    fun exportSubtitleToDownloads(
        context: Context,
        sourceFile: File,
        desiredTitle: String
    ): ExportedMedia {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            throw IOException("Altyazı dosyası bulunamadı.")
        }
        val ext = sourceFile.extension.lowercase().ifBlank { "srt" }
        val mimeType = when (ext) {
            "vtt" -> "text/vtt"
            "srt" -> "application/x-subrip"
            else -> "text/plain"
        }
        val baseName = SystemChecks.sanitizeFileName(desiredTitle)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exportViaMediaStoreQPlus(context, sourceFile, baseName, ext, mimeType)
        } else {
            exportViaAppDownloadsLegacy(context, sourceFile, baseName, ext)
        }
    }

    private fun exportViaMediaStoreQPlus(
        context: Context,
        sourceFile: File,
        baseName: String,
        extension: String,
        mimeType: String
    ): ExportedMedia {
        val resolver = context.contentResolver
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$SUBFOLDER_NAME"
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        val existingNames = queryExistingDisplayNamesQPlus(context, collection, relativePath, baseName)
        val displayName = SystemChecks.resolveUniqueFileName(baseName, extension, existingNames)

        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val itemUri = resolver.insert(collection, values)
            ?: throw IOException("MediaStore kaydı oluşturulamadı.")

        try {
            resolver.openOutputStream(itemUri)?.use { output ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw IOException("MediaStore çıktı akışı açılamadı.")

            val publishValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(itemUri, publishValues, null, null)

            return ExportedMedia(
                uriString = itemUri.toString(),
                displayName = displayName,
                fileSizeBytes = sourceFile.length()
            )
        } catch (e: Exception) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw e
        }
    }

    private fun queryExistingDisplayNamesQPlus(
        context: Context,
        collection: Uri,
        relativePath: String,
        baseName: String
    ): Set<String> {
        val names = HashSet<String>()
        val projection = arrayOf(MediaStore.Downloads.DISPLAY_NAME)
        val selection = "${MediaStore.Downloads.RELATIVE_PATH} LIKE ? AND ${MediaStore.Downloads.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("$relativePath%", "$baseName%")
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val colIndex = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                if (colIndex >= 0) {
                    while (cursor.moveToNext()) {
                        cursor.getString(colIndex)?.let { names.add(it) }
                    }
                }
            }
        }
        return names
    }

    private fun exportViaAppDownloadsLegacy(
        context: Context,
        sourceFile: File,
        baseName: String,
        extension: String
    ): ExportedMedia {
        val rootDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
            SUBFOLDER_NAME
        )
        if (!rootDir.exists()) rootDir.mkdirs()

        val existingNames = rootDir.listFiles()?.mapTo(HashSet()) { it.name }.orEmpty()
        val uniqueName = SystemChecks.resolveUniqueFileName(baseName, extension, existingNames)
        val targetFile = File(rootDir, uniqueName)

        sourceFile.inputStream().use { input ->
            targetFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )

        return ExportedMedia(
            uriString = uri.toString(),
            displayName = targetFile.name,
            fileSizeBytes = targetFile.length()
        )
    }

    fun fileExists(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(uriString)
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun deleteExportedFile(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(uriString)
            context.contentResolver.delete(uri, null, null) > 0
        } catch (_: Exception) {
            false
        }
    }

    fun buildOpenIntent(uriString: String, mimeType: String): Intent {
        val uri = Uri.parse(uriString)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildShareIntent(uriString: String, mimeType: String, title: String): Intent {
        val uri = Uri.parse(uriString)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
