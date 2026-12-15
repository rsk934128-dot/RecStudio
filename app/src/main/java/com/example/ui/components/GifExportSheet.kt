package com.example.ui.components

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.media.MediaMetadataRetriever
import android.os.Build
import android.widget.ImageView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.GifExportConfig
import com.example.model.GifExportResult
import com.example.model.GifLoopMode
import com.example.model.GifResolutionPreset
import com.example.model.RecordedVideo
import com.example.ui.GifExportState
import com.example.util.AppStrings
import com.example.util.formatDurationMs
import com.example.util.formatFileSize
import com.example.util.gifLoopLabel
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GifExportSheet(
    video: RecordedVideo,
    strings: AppStrings,
    exportState: GifExportState,
    onExport: (GifExportConfig) -> Unit,
    onCancelExport: () -> Unit,
    onShareGif: (GifExportResult) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isExporting = exportState is GifExportState.Exporting

    var resolvedDurationMs by remember(video.uri) {
        mutableLongStateOf(video.durationMs.coerceAtLeast(1000L))
    }
    var startMs by remember(video.uri) { mutableLongStateOf(0L) }
    var endMs by remember(video.uri) {
        mutableLongStateOf(video.durationMs.coerceIn(1000L, 12_000L))
    }

    LaunchedEffect(video.uri) {
        if (video.durationMs <= 1000L) {
            withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                runCatching {
                    retriever.setDataSource(context, video.uri)
                    val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    if (d > 0L) {
                        resolvedDurationMs = d
                        endMs = d.coerceAtMost(12_000L)
                    }
                }
                runCatching { retriever.release() }
            }
        }
    }

    var fps by remember(video.uri) { mutableIntStateOf(12) }
    var loopMode by remember(video.uri) { mutableStateOf(GifLoopMode.INFINITE) }
    var customLoopCount by remember(video.uri) { mutableIntStateOf(3) }
    var resolutionPreset by remember(video.uri) { mutableStateOf(GifResolutionPreset.STANDARD_480) }

    val spanMs = (endMs - startMs).coerceAtLeast(500L)
    val estimatedFrames = ((spanMs.toDouble() / (1000.0 / fps)).roundToInt() + 1).coerceIn(2, 450)

    ModalBottomSheet(
        onDismissRequest = { if (!isExporting) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.GifBox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.gifSheetTitle,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = video.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    enabled = !isExporting,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("gif_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = strings.cancel
                    )
                }
            }

            when (exportState) {
                is GifExportState.Completed -> {
                    val result = exportState.result
                    GifCompletedPreviewCard(
                        result = result,
                        strings = strings,
                        onShare = { onShareGif(result) },
                        onDone = onDismiss
                    )
                }

                is GifExportState.Exporting -> {
                    val pct = (exportState.progress * 100f).roundToInt().coerceIn(0, 100)
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.gifConvertingProgress(pct),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "$fps FPS • ${resolutionPreset.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { exportState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            OutlinedButton(
                                onClick = onCancelExport,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .testTag("gif_cancel_export_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.cancel)
                            }
                        }
                    }
                }

                GifExportState.Idle -> {
                    // Clip Range Section
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.gifRangeLabel,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "${formatDurationMs(startMs)} – ${formatDurationMs(endMs)} (${formatDurationMs(spanMs)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            RangeSlider(
                                value = startMs.toFloat()..endMs.toFloat().coerceAtLeast(startMs.toFloat() + 1f),
                                onValueChange = { range ->
                                    val maxDur = resolvedDurationMs.toFloat().coerceAtLeast(1000f)
                                    val minGap = 500f.coerceAtMost(maxDur * 0.5f)
                                    var s = range.start.coerceIn(0f, maxDur)
                                    var e = range.endInclusive.coerceIn(0f, maxDur)
                                    if (e - s < minGap) {
                                        if (abs(s - startMs) > abs(e - endMs)) {
                                            s = (e - minGap).coerceAtLeast(0f)
                                        } else {
                                            e = (s + minGap).coerceAtMost(maxDur)
                                        }
                                    }
                                    // Keep max 25s clip window so GIF stays responsive & shareable
                                    if (e - s > 25_000f) {
                                        if (abs(s - startMs) > abs(e - endMs)) {
                                            e = s + 25_000f
                                        } else {
                                            s = e - 25_000f
                                        }
                                    }
                                    startMs = s.toLong()
                                    endMs = e.toLong()
                                },
                                valueRange = 0f..resolvedDurationMs.toFloat().coerceAtLeast(1000f),
                                modifier = Modifier.testTag("gif_range_slider")
                            )
                            Text(
                                text = strings.gifEstimatedFrames(estimatedFrames),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Custom Framerate Section
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Speed,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = strings.gifFpsLabel,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "$fps FPS",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(5, 10, 15, 24).forEach { presetFps ->
                                    FilterChip(
                                        selected = fps == presetFps,
                                        onClick = { fps = presetFps },
                                        label = { Text("$presetFps FPS") },
                                        modifier = Modifier.testTag("gif_fps_$presetFps")
                                    )
                                }
                            }

                            Slider(
                                value = fps.toFloat(),
                                onValueChange = { fps = it.roundToInt().coerceIn(2, 30) },
                                valueRange = 2f..30f,
                                steps = 27,
                                modifier = Modifier.testTag("gif_fps_slider")
                            )
                        }
                    }

                    // Loop Behavior Section
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Loop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.gifLoopLabel,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GifLoopMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = loopMode == mode,
                                        onClick = { loopMode = mode },
                                        label = { Text(strings.gifLoopLabel(mode)) },
                                        modifier = Modifier.testTag("gif_loop_${mode.name.lowercase()}")
                                    )
                                }
                            }

                            AnimatedVisibility(visible = loopMode == GifLoopMode.CUSTOM) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = strings.gifLoopCountValue(customLoopCount),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            onClick = { customLoopCount = (customLoopCount - 1).coerceAtLeast(2) },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .size(40.dp)
                                                .testTag("gif_loop_dec")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Remove,
                                                    contentDescription = "Decrease loops",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = { customLoopCount = (customLoopCount + 1).coerceAtMost(20) },
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .size(40.dp)
                                                .testTag("gif_loop_inc")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = "Increase loops",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // GIF Output Resolution
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = strings.gifQualitySizeLabel,
                            style = MaterialTheme.typography.labelLarge
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GifResolutionPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = resolutionPreset == preset,
                                    onClick = { resolutionPreset = preset },
                                    label = { Text(preset.label) },
                                    modifier = Modifier.testTag("gif_res_${preset.maxSidePx}")
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            onExport(
                                GifExportConfig(
                                    startMs = startMs,
                                    endMs = endMs,
                                    fps = fps,
                                    loopMode = loopMode,
                                    customLoopCount = customLoopCount,
                                    resolution = resolutionPreset
                                )
                            )
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("gif_start_export_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GifBox,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.gifConvertButton,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GifCompletedPreviewCard(
    result: GifExportResult,
    strings: AppStrings,
    onShare: () -> Unit,
    onDone: () -> Unit
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        AndroidView(
                            factory = { ctx ->
                                ImageView(ctx).apply {
                                    scaleType = ImageView.ScaleType.FIT_CENTER
                                    runCatching {
                                        val source = ImageDecoder.createSource(ctx.contentResolver, result.uri)
                                        val drawable = ImageDecoder.decodeDrawable(source)
                                        setImageDrawable(drawable)
                                        if (drawable is AnimatedImageDrawable) {
                                            drawable.repeatCount = when (result.loopMode) {
                                                GifLoopMode.INFINITE -> AnimatedImageDrawable.REPEAT_INFINITE
                                                GifLoopMode.ONCE -> 0
                                                GifLoopMode.CUSTOM -> (result.customLoopCount - 1).coerceAtLeast(0)
                                            }
                                            drawable.start()
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                        )
                    } else {
                        val fallbackBitmap = remember(result.uri) {
                            runCatching {
                                context.contentResolver.openInputStream(result.uri)?.use { stream ->
                                    BitmapFactory.decodeStream(stream)
                                }
                            }.getOrNull()
                        }
                        if (fallbackBitmap != null) {
                            Image(
                                bitmap = fallbackBitmap.asImageBitmap(),
                                contentDescription = result.fileName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = strings.gifSuccessTitle,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Text(
                    text = "${result.fileName} • ${formatFileSize(result.sizeBytes)} • ${result.fps} FPS • ${result.frameCount}f",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = strings.gifSuccessSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDone,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("gif_done_button")
            ) {
                Text(strings.gifDoneButton)
            }
            Button(
                onClick = onShare,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .weight(1.4f)
                    .height(48.dp)
                    .testTag("gif_share_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.gifShareButton)
            }
        }
    }
}
