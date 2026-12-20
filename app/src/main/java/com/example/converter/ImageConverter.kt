package com.example.converter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.example.model.BackgroundFill
import com.example.model.ConversionOptions
import com.example.model.OutputFormat
import com.example.model.PdfPageMode
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt

object ImageConverter {

    fun decodeBitmap(context: Context, uri: Uri, maxDimension: Int = 4096): Bitmap {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
                val w = info.size.width
                val h = info.size.height
                val largest = maxOf(w, h)
                if (largest > maxDimension) {
                    val ratio = maxDimension.toFloat() / largest.toFloat()
                    decoder.setTargetSize(
                        (w * ratio).roundToInt().coerceAtLeast(1),
                        (h * ratio).roundToInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            var sampleSize = 1
            while (maxOf(boundsOpts.outWidth / sampleSize, boundsOpts.outHeight / sampleSize) > maxDimension) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: throw IllegalStateException("Không thể đọc hình ảnh")
            applyExifOrientation(context, uri, bmp)
        }
        return if (raw.config == Bitmap.Config.ARGB_8888 && raw.isMutable) {
            raw
        } else {
            raw.copy(Bitmap.Config.ARGB_8888, true).also {
                if (it !== raw) raw.recycle()
            }
        }
    }

    private fun applyExifOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        return try {
            val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                else -> return bitmap
            }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
                if (it !== bitmap) bitmap.recycle()
            }
        } catch (_: Exception) {
            bitmap
        }
    }

    fun applyTransforms(
        source: Bitmap,
        scalePercent: Int,
        grayscale: Boolean,
        flattenBackground: BackgroundFill?
    ): Bitmap {
        val scale = (scalePercent.coerceIn(10, 100)) / 100f
        val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)

        val result = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        if (flattenBackground != null) {
            canvas.drawColor(flattenBackground.colorInt)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (grayscale) {
            val cm = ColorMatrix().apply { setSaturation(0f) }
            paint.colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(source, null, Rect(0, 0, targetW, targetH), paint)
        return result
    }

    fun saveBitmap(
        bitmap: Bitmap,
        outputFile: File,
        format: OutputFormat,
        quality: Int
    ) {
        FileOutputStream(outputFile).use { out ->
            when (format) {
                OutputFormat.JPG -> {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), out)
                }
                OutputFormat.PNG -> {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                OutputFormat.WEBP -> {
                    val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        if (quality >= 100) Bitmap.CompressFormat.WEBP_LOSSLESS
                        else Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    bitmap.compress(webpFormat, quality.coerceIn(10, 100), out)
                }
                OutputFormat.BMP -> {
                    BmpEncoder.writeBmp(bitmap, out)
                }
                OutputFormat.GIF -> {
                    val encoder = AnimatedGifEncoder()
                    encoder.setSize(bitmap.width, bitmap.height)
                    encoder.setRepeat(-1)
                    encoder.setQuality(5)
                    encoder.start(out)
                    encoder.addFrame(bitmap)
                    encoder.finish()
                }
                else -> throw IllegalArgumentException("Định dạng ảnh không được hỗ trợ: ${format.label}")
            }
            out.flush()
        }
    }

    suspend fun convertSingleImage(
        context: Context,
        uri: Uri,
        targetFormat: OutputFormat,
        options: ConversionOptions,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        onProgress(0.15f, "Đang đọc hình ảnh…")
        coroutineContext.ensureActive()
        val decoded = decodeBitmap(context, uri)
        val needFlatten = targetFormat == OutputFormat.JPG || targetFormat == OutputFormat.BMP
        val processed = applyTransforms(
            source = decoded,
            scalePercent = options.scalePercent,
            grayscale = options.grayscale,
            flattenBackground = if (needFlatten) options.backgroundFill else null
        )
        if (processed !== decoded) decoded.recycle()

        onProgress(0.55f, "Đang xuất ${targetFormat.label}…")
        coroutineContext.ensureActive()

        if (targetFormat == OutputFormat.PDF) {
            writeImagesToPdf(listOf(processed), options.pdfPageMode, outputFile)
        } else {
            val bitmapForOut = if (targetFormat == OutputFormat.GIF && maxOf(processed.width, processed.height) > 720) {
                val ratio = 720f / maxOf(processed.width, processed.height)
                Bitmap.createScaledBitmap(
                    processed,
                    (processed.width * ratio).roundToInt().coerceAtLeast(1),
                    (processed.height * ratio).roundToInt().coerceAtLeast(1),
                    true
                ).also { processed.recycle() }
            } else {
                processed
            }
            saveBitmap(bitmapForOut, outputFile, targetFormat, options.imageQuality)
            bitmapForOut.recycle()
        }
        onProgress(1.0f, "Hoàn tất")
    }

    suspend fun convertMultipleImagesToPdf(
        context: Context,
        uris: List<Uri>,
        options: ConversionOptions,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        val doc = PdfDocument()
        try {
            uris.forEachIndexed { index, uri ->
                coroutineContext.ensureActive()
                onProgress(
                    (index.toFloat() / uris.size) * 0.9f,
                    "Đang thêm trang ${index + 1}/${uris.size}…"
                )
                val raw = decodeBitmap(context, uri, maxDimension = 2400)
                val bmp = applyTransforms(
                    source = raw,
                    scalePercent = options.scalePercent,
                    grayscale = options.grayscale,
                    flattenBackground = options.backgroundFill
                )
                if (bmp !== raw) raw.recycle()
                addBitmapPage(doc, bmp, index + 1, options.pdfPageMode)
                bmp.recycle()
            }
            onProgress(0.95f, "Đang lưu tệp PDF…")
            FileOutputStream(outputFile).use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        onProgress(1.0f, "Hoàn tất")
    }

    suspend fun convertMultipleImagesToGif(
        context: Context,
        uris: List<Uri>,
        options: ConversionOptions,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        val maxW = options.gifWidthPx.coerceIn(160, 640)
        FileOutputStream(outputFile).use { out ->
            val encoder = AnimatedGifEncoder()
            encoder.setRepeat(if (options.gifLoop) 0 else -1)
            encoder.setDelay(options.frameDelayMs.coerceIn(100, 5000))
            encoder.setQuality(10)
            var started = false
            var targetW = maxW
            var targetH = maxW

            uris.forEachIndexed { index, uri ->
                coroutineContext.ensureActive()
                onProgress(
                    (index.toFloat() / uris.size) * 0.92f,
                    "Đang mã hóa ảnh ${index + 1}/${uris.size}…"
                )
                val raw = decodeBitmap(context, uri, maxDimension = 1280)
                val processed = applyTransforms(
                    source = raw,
                    scalePercent = 100,
                    grayscale = options.grayscale,
                    flattenBackground = options.backgroundFill
                )
                if (processed !== raw) raw.recycle()

                if (!started) {
                    val ratio = maxW.toFloat() / processed.width.toFloat()
                    targetW = maxW
                    targetH = (processed.height * ratio).roundToInt().coerceAtLeast(1)
                    encoder.setSize(targetW, targetH)
                    encoder.start(out)
                    started = true
                }
                val frame = centerCropScale(processed, targetW, targetH, options.backgroundFill)
                processed.recycle()
                encoder.addFrame(frame)
                frame.recycle()
            }
            encoder.finish()
        }
        onProgress(1.0f, "Hoàn tất")
    }

    private fun centerCropScale(src: Bitmap, w: Int, h: Int, bg: BackgroundFill): Bitmap {
        val canvasBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBmp)
        canvas.drawColor(bg.colorInt)
        val scale = min(w.toFloat() / src.width, h.toFloat() / src.height)
        val drawW = (src.width * scale).roundToInt()
        val drawH = (src.height * scale).roundToInt()
        val left = (w - drawW) / 2
        val top = (h - drawH) / 2
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, null, Rect(left, top, left + drawW, top + drawH), paint)
        return canvasBmp
    }

    private fun writeImagesToPdf(bitmaps: List<Bitmap>, mode: PdfPageMode, outputFile: File) {
        val doc = PdfDocument()
        try {
            bitmaps.forEachIndexed { idx, bmp ->
                addBitmapPage(doc, bmp, idx + 1, mode)
            }
            FileOutputStream(outputFile).use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
    }

    private fun addBitmapPage(doc: PdfDocument, bmp: Bitmap, pageNum: Int, mode: PdfPageMode) {
        val pageWidth: Int
        val pageHeight: Int
        val destRect: Rect
        when (mode) {
            PdfPageMode.FIT_IMAGE -> {
                pageWidth = bmp.width.coerceAtLeast(1)
                pageHeight = bmp.height.coerceAtLeast(1)
                destRect = Rect(0, 0, pageWidth, pageHeight)
            }
            PdfPageMode.A4 -> {
                // 72 dpi A4 = 595 x 842
                pageWidth = 595
                pageHeight = 842
                val margin = 28
                val availW = pageWidth - margin * 2
                val availH = pageHeight - margin * 2
                val scale = min(availW.toFloat() / bmp.width, availH.toFloat() / bmp.height)
                val drawW = (bmp.width * scale).roundToInt()
                val drawH = (bmp.height * scale).roundToInt()
                val left = (pageWidth - drawW) / 2
                val top = (pageHeight - drawH) / 2
                destRect = Rect(left, top, left + drawW, top + drawH)
            }
        }
        val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
        val page = doc.startPage(info)
        page.canvas.drawColor(0xFFFFFFFF.toInt())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        page.canvas.drawBitmap(bmp, null, destRect, paint)
        doc.finishPage(page)
    }
}
