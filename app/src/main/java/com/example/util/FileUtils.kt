package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.model.MediaCategory
import com.example.model.MediaFormatDetector
import com.example.model.OutputFormat
import com.example.model.SelectedFileInfo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object FileUtils {

    fun getConvertedDir(context: Context): File {
        val dir = File(context.filesDir, "converted")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun inspectUris(context: Context, uris: List<Uri>): SelectedFileInfo? {
        if (uris.isEmpty()) return null
        val first = uris.first()
        var displayName = "tep_${System.currentTimeMillis()}"
        var totalSize = 0L

        uris.forEachIndexed { idx, uri ->
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    if (idx == 0) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)
                        }
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        totalSize += cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        val mime = context.contentResolver.getType(first) ?: "*/*"
        val ext = displayName.substringAfterLast('.', "").lowercase()
            .ifBlank { mimeToExtension(mime) }
        val category = MediaFormatDetector.detectCategory(mime, ext)

        var durationMs = 0L
        var width = 0
        var height = 0

        if (category == MediaCategory.VIDEO || category == MediaCategory.AUDIO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, first)
                durationMs = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION
                )?.toLongOrNull() ?: 0L
                if (category == MediaCategory.VIDEO) {
                    width = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                    )?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                    )?.toIntOrNull() ?: 0
                }
            } catch (_: Exception) {
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
        } else if (category == MediaCategory.IMAGE) {
            try {
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(first)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, opts)
                }
                width = opts.outWidth.coerceAtLeast(0)
                height = opts.outHeight.coerceAtLeast(0)
            } catch (_: Exception) {}
        }

        val finalName = if (uris.size > 1) "${uris.size} ảnh đã chọn" else displayName

        return SelectedFileInfo(
            uris = uris,
            displayName = finalName,
            extension = ext.uppercase(),
            mimeType = mime,
            sizeBytes = totalSize,
            category = category,
            durationMs = durationMs,
            width = width,
            height = height
        )
    }

    fun sanitizeFileName(raw: String, fallback: String = "monoconvert"): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_')
        return cleaned.ifBlank { fallback }.take(80)
    }

    fun saveToPublicStorage(
        context: Context,
        sourceFile: File,
        displayName: String,
        format: OutputFormat
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val (collection, relativePath) = when (format) {
            OutputFormat.MP3, OutputFormat.M4A, OutputFormat.WAV -> {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to
                    "${Environment.DIRECTORY_MUSIC}/covert"
            }
            OutputFormat.JPG, OutputFormat.PNG, OutputFormat.WEBP, OutputFormat.BMP, OutputFormat.GIF -> {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI to
                    "${Environment.DIRECTORY_PICTURES}/covert"
            }
            OutputFormat.PDF -> {
                MediaStore.Downloads.EXTERNAL_CONTENT_URI to
                    "${Environment.DIRECTORY_DOWNLOADS}/covert"
            }
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, format.mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = context.contentResolver.insert(collection, values) ?: return null
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            val doneValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            context.contentResolver.update(uri, doneValues, null, null)
            uri.toString()
        } catch (_: Exception) {
            context.contentResolver.delete(uri, null, null)
            null
        }
    }

    fun copyFileToUri(context: Context, sourceFile: File, destUri: Uri): Boolean {
        return try {
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getShareUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun shareFile(context: Context, filePath: String, mimeType: String) {
        val file = File(filePath)
        if (!file.exists()) return
        val uri = getShareUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Chia sẻ tệp").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun openFile(context: Context, filePath: String, mimeType: String): Boolean {
        val file = File(filePath)
        if (!file.exists()) return false
        return try {
            val uri = getShareUri(context, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun calculateFolderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun formatSizeDeltaPercent(sourceBytes: Long, outputBytes: Long): String {
        if (sourceBytes <= 0L || outputBytes <= 0L) return ""
        val delta = ((outputBytes - sourceBytes).toDouble() / sourceBytes.toDouble()) * 100.0
        return if (delta < 0) {
            "-${abs(delta).toInt()}%"
        } else {
            "+${delta.toInt()}%"
        }
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSec = (ms / 1000L).toInt()
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format(Locale.US, "%02d:%02d", min, sec)
    }

    fun formatTimestamp(ms: Long): String {
        val fmt = SimpleDateFormat("dd/MM · HH:mm", Locale.getDefault())
        return fmt.format(Date(ms))
    }

    private fun mimeToExtension(mime: String): String {
        return when (mime.lowercase()) {
            "video/mp4" -> "mp4"
            "video/quicktime" -> "mov"
            "video/webm" -> "webm"
            "video/x-matroska" -> "mkv"
            "image/png" -> "png"
            "image/jpeg" -> "jpg"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/bmp" -> "bmp"
            "audio/mpeg" -> "mp3"
            "audio/mp4", "audio/x-m4a", "audio/aac" -> "m4a"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/ogg" -> "ogg"
            "audio/flac" -> "flac"
            else -> "bin"
        }
    }
}
