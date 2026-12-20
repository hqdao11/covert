package com.example.model

import android.net.Uri

enum class MediaCategory(val labelVi: String) {
    VIDEO("Video"),
    IMAGE("Hình ảnh"),
    AUDIO("Âm thanh")
}

enum class OutputFormat(
    val extension: String,
    val label: String,
    val mimeType: String,
    val category: MediaCategory,
    val descriptionVi: String
) {
    // Audio outputs
    MP3("mp3", "MP3", "audio/mpeg", MediaCategory.AUDIO, "Phổ biến, dung lượng nhỏ"),
    M4A("m4a", "M4A", "audio/mp4", MediaCategory.AUDIO, "AAC chất lượng cao, nhanh"),
    WAV("wav", "WAV", "audio/wav", MediaCategory.AUDIO, "Không nén, nguyên bản"),

    // Animated / visual outputs
    GIF("gif", "GIF", "image/gif", MediaCategory.IMAGE, "Ảnh động lặp vô hạn"),

    // Image outputs
    JPG("jpg", "JPG", "image/jpeg", MediaCategory.IMAGE, "Ảnh nhẹ, tương thích cao"),
    PNG("png", "PNG", "image/png", MediaCategory.IMAGE, "Giữ nền trong suốt, sắc nét"),
    WEBP("webp", "WEBP", "image/webp", MediaCategory.IMAGE, "Siêu nhẹ, hiện đại"),
    BMP("bmp", "BMP", "image/bmp", MediaCategory.IMAGE, "Bitmap không nén 24-bit"),
    PDF("pdf", "PDF", "application/pdf", MediaCategory.IMAGE, "Tài liệu dễ in & chia sẻ");

    companion object {
        fun forSource(category: MediaCategory, sourceExtension: String, isMultiImage: Boolean): List<OutputFormat> {
            val ext = sourceExtension.lowercase()
            if (isMultiImage) return listOf(GIF, PDF)
            return when (category) {
                MediaCategory.VIDEO -> listOf(MP3, GIF, M4A, WAV, PNG, JPG, WEBP)
                MediaCategory.IMAGE -> listOf(JPG, PNG, WEBP, BMP, PDF, GIF).filter {
                    !(it == JPG && (ext == "jpg" || ext == "jpeg")) &&
                        it.extension != ext
                }.ifEmpty { listOf(JPG, PNG, WEBP, PDF) }
                MediaCategory.AUDIO -> listOf(MP3, M4A, WAV).filter { it.extension != ext }
                    .ifEmpty { listOf(MP3, WAV, M4A) }
            }
        }

        fun fromExtension(ext: String): OutputFormat {
            val normalized = ext.lowercase().trimStart('.')
            return when (normalized) {
                "jpeg" -> JPG
                else -> entries.firstOrNull { it.extension == normalized } ?: JPG
            }
        }
    }
}

enum class BackgroundFill(val labelVi: String, val colorInt: Int) {
    WHITE("Trắng", 0xFFFFFFFF.toInt()),
    BLACK("Đen", 0xFF0A0A0A.toInt())
}

enum class PdfPageMode(val labelVi: String) {
    FIT_IMAGE("Vừa ảnh"),
    A4("Khổ A4")
}

data class ConversionPreset(
    val id: String,
    val fromLabel: String,
    val toFormat: OutputFormat,
    val subtitleVi: String,
    val pickerMimeType: String,
    val sourceCategory: MediaCategory,
    val isMultiImage: Boolean = false
)

object DefaultPresets {
    val all = listOf(
        ConversionPreset(
            id = "mp4_mp3",
            fromLabel = "MP4",
            toFormat = OutputFormat.MP3,
            subtitleVi = "Tách âm thanh",
            pickerMimeType = "video/*",
            sourceCategory = MediaCategory.VIDEO
        ),
        ConversionPreset(
            id = "mp4_gif",
            fromLabel = "MP4",
            toFormat = OutputFormat.GIF,
            subtitleVi = "Tạo ảnh động",
            pickerMimeType = "video/*",
            sourceCategory = MediaCategory.VIDEO
        ),
        ConversionPreset(
            id = "png_jpg",
            fromLabel = "PNG",
            toFormat = OutputFormat.JPG,
            subtitleVi = "Giảm dung lượng",
            pickerMimeType = "image/*",
            sourceCategory = MediaCategory.IMAGE
        ),
        ConversionPreset(
            id = "jpg_png",
            fromLabel = "JPG",
            toFormat = OutputFormat.PNG,
            subtitleVi = "Chất lượng gốc",
            pickerMimeType = "image/*",
            sourceCategory = MediaCategory.IMAGE
        ),
        ConversionPreset(
            id = "img_webp",
            fromLabel = "ẢNH",
            toFormat = OutputFormat.WEBP,
            subtitleVi = "Nén siêu nhẹ",
            pickerMimeType = "image/*",
            sourceCategory = MediaCategory.IMAGE
        ),
        ConversionPreset(
            id = "mp4_wav",
            fromLabel = "MP4",
            toFormat = OutputFormat.WAV,
            subtitleVi = "Âm thanh lossless",
            pickerMimeType = "video/*",
            sourceCategory = MediaCategory.VIDEO
        ),
        ConversionPreset(
            id = "mp4_m4a",
            fromLabel = "MP4",
            toFormat = OutputFormat.M4A,
            subtitleVi = "Trích xuất nhanh",
            pickerMimeType = "video/*",
            sourceCategory = MediaCategory.VIDEO
        ),
        ConversionPreset(
            id = "img_pdf",
            fromLabel = "ẢNH",
            toFormat = OutputFormat.PDF,
            subtitleVi = "Gộp thành PDF",
            pickerMimeType = "image/*",
            sourceCategory = MediaCategory.IMAGE,
            isMultiImage = true
        ),
        ConversionPreset(
            id = "wav_mp3",
            fromLabel = "AUDIO",
            toFormat = OutputFormat.MP3,
            subtitleVi = "Đổi sang MP3",
            pickerMimeType = "audio/*",
            sourceCategory = MediaCategory.AUDIO
        ),
        ConversionPreset(
            id = "mp4_png",
            fromLabel = "MP4",
            toFormat = OutputFormat.PNG,
            subtitleVi = "Chụp khung hình",
            pickerMimeType = "video/*",
            sourceCategory = MediaCategory.VIDEO
        )
    )
}

data class ConversionOptions(
    val outputName: String = "",
    // Audio
    val audioBitrateKbps: Int = 128,
    // Image
    val imageQuality: Int = 100,
    val scalePercent: Int = 100,
    val backgroundFill: BackgroundFill = BackgroundFill.WHITE,
    val grayscale: Boolean = false,
    // GIF from video
    val gifFps: Int = 8,
    val gifWidthPx: Int = 320,
    val gifStartMs: Long = 0L,
    val gifEndMs: Long = 5000L,
    val gifLoop: Boolean = true,
    // GIF from images
    val frameDelayMs: Int = 500,
    // Video frame extraction
    val frameTimestampMs: Long = 0L,
    // PDF
    val pdfPageMode: PdfPageMode = PdfPageMode.FIT_IMAGE
)

data class SelectedFileInfo(
    val uris: List<Uri>,
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val sizeBytes: Long,
    val category: MediaCategory,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0
) {
    val primaryUri: Uri get() = uris.first()
    val isMultiImage: Boolean get() = uris.size > 1 && category == MediaCategory.IMAGE
    val baseName: String
        get() = displayName.substringBeforeLast('.').ifBlank { "monoconvert" }
}

sealed interface ConversionState {
    data object Idle : ConversionState
    data class Running(val progress: Float, val statusMessage: String) : ConversionState
    data class Success(
        val historyId: Long,
        val outputPath: String,
        val outputName: String,
        val sourceExtension: String,
        val targetFormat: OutputFormat,
        val sourceSizeBytes: Long,
        val outputSizeBytes: Long,
        val savedPublicUri: String? = null
    ) : ConversionState
    data class Error(val message: String) : ConversionState
}

enum class HistoryFilter(val labelVi: String) {
    ALL("Tất cả"),
    VIDEO("Video"),
    IMAGE("Ảnh"),
    AUDIO("Âm thanh")
}

object MediaFormatDetector {
    private val videoExts = setOf("mp4", "mov", "mkv", "webm", "3gp", "avi", "m4v", "ts")
    private val imageExts = setOf("png", "jpg", "jpeg", "webp", "bmp", "gif", "heic", "heif")
    private val audioExts = setOf("mp3", "m4a", "wav", "aac", "ogg", "flac", "opus", "wma", "amr")

    fun detectCategory(mimeType: String, extension: String): MediaCategory {
        val ext = extension.lowercase()
        return when {
            mimeType.startsWith("video/") || ext in videoExts -> MediaCategory.VIDEO
            mimeType.startsWith("image/") || ext in imageExts -> MediaCategory.IMAGE
            mimeType.startsWith("audio/") || ext in audioExts -> MediaCategory.AUDIO
            else -> MediaCategory.IMAGE
        }
    }
}
