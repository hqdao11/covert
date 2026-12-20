package com.example.converter

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.model.ConversionOptions
import com.example.model.OutputFormat
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

object VideoVisualConverter {

    fun loadFrameAt(context: Context, uri: Uri, timestampMs: Long, maxWidth: Int = 640): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val raw = retriever.getFrameAtTime(
                timestampMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: retriever.getFrameAtTime(0L)
            raw?.let { scaleDownIfNeeded(it, maxWidth) }
        } catch (_: Exception) {
            null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    suspend fun convertVideoToGif(
        context: Context,
        uri: Uri,
        totalDurationMs: Long,
        options: ConversionOptions,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val startMs = options.gifStartMs.coerceAtLeast(0L)
            val endMs = options.gifEndMs.coerceAtMost(
                if (totalDurationMs > 0) totalDurationMs else startMs + 5000L
            ).coerceAtLeast(startMs + 300L)
            val clipDurationMs = (endMs - startMs).coerceAtLeast(300L)

            val fps = options.gifFps.coerceIn(4, 15)
            val frameStepMs = (1000f / fps).roundToInt().toLong().coerceAtLeast(66L)
            val maxFrames = ((clipDurationMs / frameStepMs) + 1).toInt().coerceIn(2, 120)
            val targetWidth = options.gifWidthPx.coerceIn(160, 640)

            FileOutputStream(outputFile).use { out ->
                val encoder = AnimatedGifEncoder()
                encoder.setRepeat(if (options.gifLoop) 0 else -1)
                encoder.setDelay(frameStepMs.toInt())
                encoder.setQuality(12)
                var started = false

                for (i in 0 until maxFrames) {
                    coroutineContext.ensureActive()
                    val tMs = (startMs + i * frameStepMs).coerceAtMost(endMs)
                    val progress = (i.toFloat() / maxFrames.toFloat()) * 0.95f
                    onProgress(progress, "Đang tạo khung hình GIF ${i + 1}/$maxFrames…")

                    val rawFrame = retriever.getFrameAtTime(
                        tMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST
                    ) ?: retriever.getFrameAtTime(
                        tMs * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    ) ?: continue

                    val scaled = scaleToWidth(rawFrame, targetWidth)
                    if (scaled !== rawFrame) rawFrame.recycle()

                    val finalFrame = if (options.grayscale) {
                        val bw = ImageConverter.applyTransforms(scaled, 100, true, null)
                        scaled.recycle()
                        bw
                    } else {
                        scaled
                    }

                    if (!started) {
                        encoder.setSize(finalFrame.width, finalFrame.height)
                        encoder.start(out)
                        started = true
                    }
                    encoder.addFrame(finalFrame)
                    finalFrame.recycle()
                }

                if (!started) {
                    throw IllegalStateException("Không trích xuất được khung hình nào từ video.")
                }
                onProgress(0.97f, "Đang hoàn tất GIF…")
                encoder.finish()
            }
            onProgress(1.0f, "Hoàn tất")
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    suspend fun extractVideoFrame(
        context: Context,
        uri: Uri,
        targetFormat: OutputFormat,
        options: ConversionOptions,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        onProgress(0.25f, "Đang trích xuất khung hình…")
        coroutineContext.ensureActive()
        val retriever = MediaMetadataRetriever()
        val raw = try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(
                options.frameTimestampMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST
            ) ?: retriever.getFrameAtTime(0L)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        } ?: throw IllegalStateException("Không thể đọc khung hình từ video này.")

        onProgress(0.65f, "Đang xuất ${targetFormat.label}…")
        val processed = ImageConverter.applyTransforms(
            source = raw,
            scalePercent = options.scalePercent,
            grayscale = options.grayscale,
            flattenBackground = if (targetFormat == OutputFormat.JPG || targetFormat == OutputFormat.BMP) {
                options.backgroundFill
            } else null
        )
        if (processed !== raw) raw.recycle()
        ImageConverter.saveBitmap(processed, outputFile, targetFormat, options.imageQuality)
        processed.recycle()
        onProgress(1.0f, "Hoàn tất")
    }

    private fun scaleToWidth(src: Bitmap, targetWidth: Int): Bitmap {
        if (src.width <= 0 || src.height <= 0) return src
        val ratio = targetWidth.toFloat() / src.width.toFloat()
        val targetH = (src.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, targetWidth, targetH, true)
    }

    private fun scaleDownIfNeeded(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        return scaleToWidth(src, maxWidth)
    }
}
