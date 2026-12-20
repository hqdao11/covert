package com.example.converter

import android.content.Context
import com.example.model.ConversionOptions
import com.example.model.MediaCategory
import com.example.model.OutputFormat
import com.example.model.SelectedFileInfo
import java.io.File

object ConversionEngine {

    suspend fun execute(
        context: Context,
        file: SelectedFileInfo,
        targetFormat: OutputFormat,
        options: ConversionOptions,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ) {
        when {
            file.isMultiImage && targetFormat == OutputFormat.PDF -> {
                ImageConverter.convertMultipleImagesToPdf(
                    context, file.uris, options, outputFile, onProgress
                )
            }
            file.isMultiImage && targetFormat == OutputFormat.GIF -> {
                ImageConverter.convertMultipleImagesToGif(
                    context, file.uris, options, outputFile, onProgress
                )
            }
            file.category == MediaCategory.IMAGE -> {
                ImageConverter.convertSingleImage(
                    context, file.primaryUri, targetFormat, options, outputFile, onProgress
                )
            }
            file.category == MediaCategory.VIDEO && targetFormat == OutputFormat.GIF -> {
                VideoVisualConverter.convertVideoToGif(
                    context, file.primaryUri, file.durationMs, options, outputFile, onProgress
                )
            }
            file.category == MediaCategory.VIDEO && targetFormat in setOf(
                OutputFormat.PNG, OutputFormat.JPG, OutputFormat.WEBP, OutputFormat.BMP
            ) -> {
                VideoVisualConverter.extractVideoFrame(
                    context, file.primaryUri, targetFormat, options, outputFile, onProgress
                )
            }
            (file.category == MediaCategory.VIDEO || file.category == MediaCategory.AUDIO) &&
                targetFormat == OutputFormat.MP3 -> {
                Mp3Converter.convertToMp3(
                    context, file.primaryUri, options.audioBitrateKbps, outputFile, onProgress
                )
            }
            (file.category == MediaCategory.VIDEO || file.category == MediaCategory.AUDIO) &&
                targetFormat == OutputFormat.M4A -> {
                AudioMediaConverter.convertToM4a(
                    context, file.primaryUri, options.audioBitrateKbps, outputFile, onProgress
                )
            }
            (file.category == MediaCategory.VIDEO || file.category == MediaCategory.AUDIO) &&
                targetFormat == OutputFormat.WAV -> {
                AudioMediaConverter.convertToWav(
                    context, file.primaryUri, outputFile, onProgress
                )
            }
            else -> {
                throw IllegalArgumentException(
                    "Chưa hỗ trợ chuyển từ ${file.extension} sang ${targetFormat.label}."
                )
            }
        }
    }
}
