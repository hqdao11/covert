package com.example.ui.screens

import android.graphics.Bitmap
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.BackgroundFill
import com.example.model.ConversionOptions
import com.example.model.ConversionState
import com.example.model.MediaCategory
import com.example.model.OutputFormat
import com.example.model.PdfPageMode
import com.example.model.SelectedFileInfo
import com.example.ui.components.ConversionPairRow
import com.example.ui.components.FormatBadge
import com.example.ui.components.HairlineCard
import com.example.ui.components.MonoOutlinedButton
import com.example.ui.components.MonoPrimaryButton
import com.example.ui.components.MonoSectionHeader
import com.example.ui.components.MonoSelectableChip
import com.example.ui.theme.SansFont
import com.example.util.FileUtils
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConvertStudioScreen(
    file: SelectedFileInfo,
    availableFormats: List<OutputFormat>,
    targetFormat: OutputFormat,
    options: ConversionOptions,
    conversionState: ConversionState,
    videoPreviewFrame: Bitmap?,
    onBack: () -> Unit,
    onChangeFile: () -> Unit,
    onSelectFormat: (OutputFormat) -> Unit,
    onUpdateOptions: ((ConversionOptions) -> ConversionOptions) -> Unit,
    onSeekVideoPreview: (Long) -> Unit,
    onStartConvert: () -> Unit,
    onCancelConvert: () -> Unit,
    onRetry: () -> Unit,
    onSaveToDevice: (ConversionState.Success) -> Unit,
    onShare: (ConversionState.Success) -> Unit,
    onOpen: (ConversionState.Success) -> Unit,
    onConvertAnother: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    var showNameDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("studio_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.studio_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                if (conversionState is ConversionState.Idle) {
                    MonoOutlinedButton(
                        text = stringResource(R.string.change_file),
                        onClick = onChangeFile,
                        modifier = Modifier.testTag("studio_change_file_button")
                    )
                }
            }

            AnimatedContent(
                targetState = conversionState,
                transitionSpec = {
                    (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.985f, animationSpec = tween(220))) togetherWith
                        fadeOut(tween(140))
                },
                contentKey = { it::class },
                label = "studio_state",
                modifier = Modifier.weight(1f)
            ) { state ->
                when (state) {
                    is ConversionState.Idle -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            // Preview header card
                            item {
                                SourceFilePreviewCard(
                                    file = file,
                                    targetFormat = targetFormat,
                                    videoPreviewFrame = videoPreviewFrame
                                )
                            }

                            // Target format selector
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MonoSectionHeader(title = stringResource(R.string.target_format_label))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        availableFormats.forEach { fmt ->
                                            MonoSelectableChip(
                                                label = fmt.label,
                                                selected = fmt == targetFormat,
                                                onClick = { onSelectFormat(fmt) },
                                                modifier = Modifier.testTag("format_chip_${fmt.extension}")
                                            )
                                        }
                                    }
                                    Text(
                                        text = targetFormat.descriptionVi,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Contextual Options
                            item {
                                ContextualOptionsCard(
                                    file = file,
                                    targetFormat = targetFormat,
                                    options = options,
                                    onUpdateOptions = onUpdateOptions,
                                    onSeekVideoPreview = onSeekVideoPreview
                                )
                            }

                            // Convert CTA
                            item {
                                MonoPrimaryButton(
                                    text = "${stringResource(R.string.convert_now)}  →  ${targetFormat.label}",
                                    onClick = { showNameDialog = true },
                                    modifier = Modifier.testTag("convert_now_button")
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                            }
                        }
                    }

                    is ConversionState.Running -> {
                        ConvertingProgressView(
                            file = file,
                            targetFormat = targetFormat,
                            progress = state.progress,
                            statusMessage = state.statusMessage,
                            onCancel = onCancelConvert
                        )
                    }

                    is ConversionState.Success -> {
                        ConversionSuccessView(
                            result = state,
                            onSaveToDevice = { onSaveToDevice(state) },
                            onShare = { onShare(state) },
                            onOpen = { onOpen(state) },
                            onConvertAnother = onConvertAnother
                        )
                    }

                    is ConversionState.Error -> {
                        ConversionErrorView(
                            message = state.message,
                            onRetry = onRetry,
                            onBack = onBack
                        )
                    }
                }
            }
        }
    }

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(R.string.dialog_output_name_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                OutlinedTextField(
                    value = options.outputName,
                    onValueChange = { v -> onUpdateOptions { it.copy(outputName = v) } },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = file.baseName,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    suffix = {
                        Text(
                            text = ".${targetFormat.extension}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = SansFont,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("output_name_dialog_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNameDialog = false
                        onStartConvert()
                    },
                    modifier = Modifier.testTag("output_name_dialog_confirm")
                ) {
                    Text(
                        text = stringResource(R.string.dialog_start_convert),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showNameDialog = false },
                    modifier = Modifier.testTag("output_name_dialog_cancel")
                ) {
                    Text(
                        text = stringResource(R.string.cancel_button),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }
}

@Composable
private fun SourceFilePreviewCard(
    file: SelectedFileInfo,
    targetFormat: OutputFormat,
    videoPreviewFrame: Bitmap?
) {
    HairlineCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        file.isMultiImage -> {
                            Icon(
                                imageVector = Icons.Outlined.Collections,
                                contentDescription = stringResource(R.string.cd_preview),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        file.category == MediaCategory.IMAGE -> {
                            AsyncImage(
                                model = file.primaryUri,
                                contentDescription = stringResource(R.string.cd_preview),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        file.category == MediaCategory.VIDEO && videoPreviewFrame != null -> {
                            Image(
                                bitmap = videoPreviewFrame.asImageBitmap(),
                                contentDescription = stringResource(R.string.cd_preview),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Outlined.AudioFile,
                                contentDescription = stringResource(R.string.cd_preview),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    ConversionPairRow(fromExt = file.extension, toExt = targetFormat.label)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = file.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val metaParts = buildList {
                        if (file.sizeBytes > 0) add(FileUtils.formatFileSize(file.sizeBytes))
                        if (file.width > 0 && file.height > 0) add("${file.width}×${file.height}")
                        if (file.durationMs > 0) add(FileUtils.formatDuration(file.durationMs))
                    }
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = SansFont),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextualOptionsCard(
    file: SelectedFileInfo,
    targetFormat: OutputFormat,
    options: ConversionOptions,
    onUpdateOptions: ((ConversionOptions) -> ConversionOptions) -> Unit,
    onSeekVideoPreview: (Long) -> Unit
) {
    val isAudioOutput = targetFormat == OutputFormat.MP3 || targetFormat == OutputFormat.M4A
    val isImageQuality = targetFormat == OutputFormat.JPG || targetFormat == OutputFormat.WEBP
    val isRasterImage = targetFormat in setOf(OutputFormat.JPG, OutputFormat.PNG, OutputFormat.WEBP, OutputFormat.BMP)
    val isVideoToGif = file.category == MediaCategory.VIDEO && targetFormat == OutputFormat.GIF
    val isVideoToFrame = file.category == MediaCategory.VIDEO && isRasterImage
    val isMultiImageGif = file.isMultiImage && targetFormat == OutputFormat.GIF
    val isPdf = targetFormat == OutputFormat.PDF

    // WAV has no configurable parameters
    if (targetFormat == OutputFormat.WAV) return

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MonoSectionHeader(title = stringResource(R.string.options_label))
        HairlineCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Audio Bitrate
                if (isAudioOutput) {
                    val bitrates = if (targetFormat == OutputFormat.MP3) {
                        listOf(96, 128, 192, 256)
                    } else {
                        listOf(96, 128, 192)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.opt_bitrate),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            bitrates.forEach { kbps ->
                                MonoSelectableChip(
                                    label = "$kbps",
                                    sublabel = "kbps",
                                    selected = options.audioBitrateKbps == kbps,
                                    onClick = { onUpdateOptions { it.copy(audioBitrateKbps = kbps) } },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Video -> GIF options
                if (isVideoToGif) {
                    val maxDurMs = file.durationMs.coerceAtLeast(1000L).toFloat()
                    val maxTrimCap = minOf(maxDurMs, 15_000f)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.opt_trim),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${FileUtils.formatDuration(options.gifStartMs)} – ${FileUtils.formatDuration(options.gifEndMs)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = SansFont),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        RangeSlider(
                            value = options.gifStartMs.toFloat().coerceIn(0f, maxDurMs)..
                                options.gifEndMs.toFloat().coerceIn(0f, maxDurMs),
                            onValueChange = { range ->
                                val start = range.start.toLong()
                                val end = range.endInclusive.toLong().coerceAtLeast(start + 500L)
                                    .coerceAtMost(start + maxTrimCap.toLong())
                                onUpdateOptions { it.copy(gifStartMs = start, gifEndMs = end) }
                            },
                            valueRange = 0f..maxDurMs,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.outline
                            )
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.opt_fps),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(6, 8, 10, 12).forEach { fps ->
                                MonoSelectableChip(
                                    label = "${fps}fps",
                                    selected = options.gifFps == fps,
                                    onClick = { onUpdateOptions { it.copy(gifFps = fps) } },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.opt_width),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(240, 320, 480).forEach { w ->
                                MonoSelectableChip(
                                    label = "${w}px",
                                    selected = options.gifWidthPx == w,
                                    onClick = { onUpdateOptions { it.copy(gifWidthPx = w) } },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    SwitchOptionRow(
                        title = stringResource(R.string.opt_loop),
                        checked = options.gifLoop,
                        onCheckedChange = { c -> onUpdateOptions { it.copy(gifLoop = c) } }
                    )
                }

                // Multi-image GIF delay
                if (isMultiImageGif) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.opt_frame_delay),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(300 to "0.3s", 500 to "0.5s", 1000 to "1.0s", 1500 to "1.5s").forEach { (ms, label) ->
                                MonoSelectableChip(
                                    label = label,
                                    selected = options.frameDelayMs == ms,
                                    onClick = { onUpdateOptions { it.copy(frameDelayMs = ms) } },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    SwitchOptionRow(
                        title = stringResource(R.string.opt_loop),
                        checked = options.gifLoop,
                        onCheckedChange = { c -> onUpdateOptions { it.copy(gifLoop = c) } }
                    )
                }

                // Video frame timestamp slider
                if (isVideoToFrame && file.durationMs > 0L) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.opt_frame_time),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = FileUtils.formatDuration(options.frameTimestampMs),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = SansFont),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = options.frameTimestampMs.toFloat().coerceIn(0f, file.durationMs.toFloat()),
                            onValueChange = { v ->
                                val ms = v.toLong()
                                onUpdateOptions { it.copy(frameTimestampMs = ms) }
                            },
                            onValueChangeFinished = {
                                onSeekVideoPreview(options.frameTimestampMs)
                            },
                            valueRange = 0f..file.durationMs.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.outline
                            )
                        )
                    }
                }

                // JPG / WEBP quality slider
                if (isImageQuality) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.opt_quality),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${options.imageQuality}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = SansFont,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = options.imageQuality.toFloat(),
                            onValueChange = { v -> onUpdateOptions { it.copy(imageQuality = v.toInt()) } },
                            valueRange = 15f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.outline
                            )
                        )
                    }
                }

                // Resize scale
                if (isRasterImage) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.opt_scale),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(100, 75, 50, 25).forEach { pct ->
                                MonoSelectableChip(
                                    label = "$pct%",
                                    selected = options.scalePercent == pct,
                                    onClick = { onUpdateOptions { it.copy(scalePercent = pct) } },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Background fill for flattening PNG->JPG / BMP
                if (targetFormat == OutputFormat.JPG || targetFormat == OutputFormat.BMP) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.opt_bg_fill),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BackgroundFill.entries.forEach { bg ->
                                MonoSelectableChip(
                                    label = bg.labelVi,
                                    selected = options.backgroundFill == bg,
                                    onClick = { onUpdateOptions { it.copy(backgroundFill = bg) } },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // PDF page mode
                if (isPdf) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.opt_pdf_page),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PdfPageMode.entries.forEach { mode ->
                                MonoSelectableChip(
                                    label = mode.labelVi,
                                    selected = options.pdfPageMode == mode,
                                    onClick = { onUpdateOptions { it.copy(pdfPageMode = mode) } },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Monochrome grayscale filter toggle for visual outputs
                if (isRasterImage || isVideoToGif || targetFormat == OutputFormat.GIF || isPdf) {
                    SwitchOptionRow(
                        title = stringResource(R.string.opt_grayscale),
                        checked = options.grayscale,
                        onCheckedChange = { c -> onUpdateOptions { it.copy(grayscale = c) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchOptionRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline
            )
        )
    }
}

@Composable
private fun ConvertingProgressView(
    file: SelectedFileInfo,
    targetFormat: OutputFormat,
    progress: Float,
    statusMessage: String,
    onCancel: () -> Unit
) {
    val smoothProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "convert_progress"
    )
    val pct = (smoothProgress * 100f).toInt().coerceIn(0, 100)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        ConversionPairRow(fromExt = file.extension, toExt = targetFormat.label)
        Spacer(modifier = Modifier.height(28.dp))
        Text(
            text = "$pct%",
            style = MaterialTheme.typography.displaySmall.copy(
                fontFamily = SansFont,
                fontWeight = FontWeight.Bold
            ),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { smoothProgress },
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.outline,
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = statusMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(32.dp))
        MonoOutlinedButton(
            text = stringResource(R.string.cancel_button),
            onClick = onCancel,
            modifier = Modifier.testTag("cancel_convert_button")
        )
    }
}

@Composable
private fun ConversionSuccessView(
    result: ConversionState.Success,
    onSaveToDevice: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onConvertAnother: () -> Unit
) {
    val context = LocalContext.current
    val delta = FileUtils.formatSizeDeltaPercent(result.sourceSizeBytes, result.outputSizeBytes)
    val isAudio = result.targetFormat in setOf(OutputFormat.MP3, OutputFormat.M4A, OutputFormat.WAV)
    val isImage = result.targetFormat in setOf(
        OutputFormat.JPG, OutputFormat.PNG, OutputFormat.WEBP, OutputFormat.BMP, OutputFormat.GIF
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.done_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = result.outputName,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = SansFont),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Size comparison card
        item {
            HairlineCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = result.sourceExtension,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = FileUtils.formatFileSize(result.sourceSizeBytes),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = SansFont),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.SwapHoriz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (delta.isNotEmpty()) {
                                FormatBadge(text = delta, inverted = true)
                            }
                            Text(
                                text = result.targetFormat.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = FileUtils.formatFileSize(result.outputSizeBytes),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = SansFont,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Image preview or Audio inline player
        if (isImage) {
            item {
                HairlineCard(modifier = Modifier.fillMaxWidth()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(File(result.outputPath))
                            .crossfade(true)
                            .build(),
                        contentDescription = stringResource(R.string.cd_preview),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                }
            }
        } else if (isAudio) {
            item {
                InlineAudioPreviewCard(filePath = result.outputPath)
            }
        }

        // Primary actions
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MonoPrimaryButton(
                    text = stringResource(R.string.share_file),
                    onClick = onShare,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("result_share_button")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MonoOutlinedButton(
                        text = if (result.savedPublicUri != null) {
                            stringResource(R.string.saved_to_device)
                        } else {
                            stringResource(R.string.save_to_device)
                        },
                        onClick = onSaveToDevice,
                        enabled = result.savedPublicUri == null,
                        leadingIcon = {
                            Icon(
                                imageVector = if (result.savedPublicUri != null) Icons.Outlined.Check else Icons.Outlined.SaveAlt,
                                contentDescription = null,
                                tint = if (result.savedPublicUri != null) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("result_save_button")
                    )
                    MonoOutlinedButton(
                        text = stringResource(R.string.open_file),
                        onClick = onOpen,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("result_open_button")
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                MonoOutlinedButton(
                    text = stringResource(R.string.convert_another),
                    onClick = onConvertAnother,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("result_convert_another_button")
                )
            }
        }
    }
}

@Composable
private fun InlineAudioPreviewCard(filePath: String) {
    var isPlaying by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var durationMs by remember { mutableStateOf(0L) }
    val player = remember(filePath) { MediaPlayer() }

    DisposableEffect(player, filePath) {
        player.setOnPreparedListener { mp ->
            isPrepared = true
            durationMs = runCatching { mp.duration.toLong() }.getOrDefault(0L)
        }
        player.setOnCompletionListener { isPlaying = false }
        runCatching {
            player.setDataSource(filePath)
            player.prepareAsync()
        }
        onDispose {
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
    }

    HairlineCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = {
                    if (!isPrepared) return@Surface
                    if (isPlaying) {
                        runCatching { player.pause() }
                        isPlaying = false
                    } else {
                        runCatching { player.start() }
                        isPlaying = true
                    }
                },
                enabled = isPrepared,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("audio_preview_play_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.cd_pause_audio else R.string.cd_play_audio
                        ),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        !isPrepared -> "Đang tải bản nghe thử…"
                        isPlaying -> "Đang phát thử…"
                        else -> "Nghe thử âm thanh"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isPrepared) FileUtils.formatDuration(durationMs) else "--:--",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = SansFont),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ConversionErrorView(
    message: String,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.error_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(28.dp))
        MonoPrimaryButton(
            text = stringResource(R.string.retry_button),
            onClick = onRetry
        )
        Spacer(modifier = Modifier.height(10.dp))
        MonoOutlinedButton(
            text = stringResource(R.string.cd_back),
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
