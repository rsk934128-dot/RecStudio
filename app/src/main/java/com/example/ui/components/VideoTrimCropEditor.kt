package com.example.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.CropAspectPreset
import com.example.data.NormalizedCropRect
import com.example.model.RecordedVideo
import com.example.ui.VideoExportState
import com.example.ui.theme.RecordCrimson
import com.example.util.AppStrings
import com.example.util.formatDurationMs
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class CropDragHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    MOVE_BOX,
    NONE
}

@Composable
fun VideoTrimCropEditor(
    video: RecordedVideo,
    strings: AppStrings,
    exportState: VideoExportState,
    loadTimelineFrames: suspend (Uri, Long) -> List<Bitmap>,
    onBack: () -> Unit,
    onExport: (trimStartMs: Long, trimEndMs: Long, cropRect: NormalizedCropRect) -> Unit,
    onCancelExport: () -> Unit
) {
    val isExporting = exportState is VideoExportState.Exporting

    BackHandler(enabled = !isExporting) {
        onBack()
    }

    val context = LocalContext.current
    var resolvedWidth by remember(video.uri) { mutableIntStateOf(video.width) }
    var resolvedHeight by remember(video.uri) { mutableIntStateOf(video.height) }
    var durationMs by remember(video.uri) {
        mutableLongStateOf(video.durationMs.coerceAtLeast(1000L))
    }

    var trimStartMs by remember(video.uri) { mutableLongStateOf(0L) }
    var trimEndMs by remember(video.uri) { mutableLongStateOf(video.durationMs.coerceAtLeast(1000L)) }
    var cropRect by remember(video.uri) { mutableStateOf(NormalizedCropRect()) }
    var selectedAspectPreset by remember(video.uri) { mutableStateOf(CropAspectPreset.ORIGINAL) }

    var timelineFrames by remember(video.uri) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }

    // Ensure accurate dimensions & duration even for older recordings
    LaunchedEffect(video.uri) {
        withContext(Dispatchers.IO) {
            if (resolvedWidth <= 0 || resolvedHeight <= 0 || durationMs <= 1000L) {
                val retriever = MediaMetadataRetriever()
                runCatching {
                    retriever.setDataSource(context, video.uri)
                    val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                    val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0
                    val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    if (w > 0 && h > 0) {
                        resolvedWidth = w
                        resolvedHeight = h
                    }
                    if (d > 0L) {
                        val prevDuration = durationMs
                        durationMs = d
                        if (trimEndMs == prevDuration || trimEndMs > d) {
                            trimEndMs = d
                        }
                    }
                }
                runCatching { retriever.release() }
            }
        }
        timelineFrames = loadTimelineFrames(video.uri, durationMs)
    }

    // Keep preview playback looping smoothly inside [trimStartMs, trimEndMs]
    LaunchedEffect(videoViewRef, trimStartMs, trimEndMs, isPlaying) {
        while (true) {
            val vv = videoViewRef
            if (vv != null) {
                runCatching {
                    val pos = vv.currentPosition.toLong()
                    currentPosMs = pos
                    if (vv.isPlaying && pos >= trimEndMs - 80L) {
                        vv.seekTo(trimStartMs.toInt())
                    }
                }
            }
            delay(100L)
        }
    }

    DisposableEffect(video.uri) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    val videoAspect = remember(resolvedWidth, resolvedHeight) {
        if (resolvedWidth > 0 && resolvedHeight > 0) {
            (resolvedWidth.toFloat() / resolvedHeight.toFloat()).coerceIn(0.35f, 2.5f)
        } else {
            9f / 16f
        }
    }

    fun applyAspectPreset(preset: CropAspectPreset) {
        selectedAspectPreset = preset
        when (preset) {
            CropAspectPreset.ORIGINAL -> {
                cropRect = NormalizedCropRect()
            }
            CropAspectPreset.FREE -> {
                // Keep current rectangle for free dragging
            }
            else -> {
                val targetPixelRatio = preset.ratio ?: return
                // In normalized [0..1] coords: (normW * videoAspect) / normH = targetPixelRatio
                val normRatio = targetPixelRatio / videoAspect
                val normW: Float
                val normH: Float
                if (normRatio >= 1f) {
                    normW = 0.92f
                    normH = (normW / normRatio).coerceIn(0.2f, 0.92f)
                } else {
                    normH = 0.92f
                    normW = (normH * normRatio).coerceIn(0.2f, 0.92f)
                }
                val left = (1f - normW) / 2f
                val top = (1f - normH) / 2f
                cropRect = NormalizedCropRect(
                    left = left,
                    top = top,
                    right = left + normW,
                    bottom = top + normH
                )
            }
        }
    }

    fun resetEdits() {
        trimStartMs = 0L
        trimEndMs = durationMs
        selectedAspectPreset = CropAspectPreset.ORIGINAL
        cropRect = NormalizedCropRect()
        videoViewRef?.seekTo(0)
    }

    val clippedDurationMs = (trimEndMs - trimStartMs).coerceAtLeast(0L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090B10))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Editor Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                enabled = !isExporting,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("editor_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.cancel,
                    tint = Color.White
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.editorTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                if (resolvedWidth > 0 && resolvedHeight > 0 && !cropRect.isFullFrame) {
                    val outW = ((cropRect.right - cropRect.left) * resolvedWidth).roundToInt()
                    val outH = ((cropRect.bottom - cropRect.top) * resolvedHeight).roundToInt()
                    Text(
                        text = "${outW}×${outH} • ${formatDurationMs(clippedDurationMs)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                } else {
                    Text(
                        text = formatDurationMs(clippedDurationMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            TextButton(
                onClick = ::resetEdits,
                enabled = !isExporting,
                modifier = Modifier.testTag("editor_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.resetEdits,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }

        // Preview Stage with Interactive Crop Box
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .then(
                        if (maxWidth / maxHeight.coerceAtLeast(1.dp) > videoAspect) {
                            Modifier.fillMaxHeight().aspectRatio(videoAspect)
                        } else {
                            Modifier.fillMaxWidth().aspectRatio(videoAspect)
                        }
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black)
            ) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(video.uri)
                            setOnPreparedListener { mp: MediaPlayer ->
                                val d = mp.duration.toLong()
                                if (d > 0L) {
                                    durationMs = d
                                    if (trimEndMs <= 1000L || trimEndMs > d) {
                                        trimEndMs = d
                                    }
                                }
                                mp.isLooping = false
                                seekTo(trimStartMs.toInt())
                                start()
                                isPlaying = true
                            }
                            setOnCompletionListener {
                                seekTo(trimStartMs.toInt())
                                start()
                                isPlaying = true
                            }
                            videoViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                InteractiveCropOverlay(
                    cropRect = cropRect,
                    aspectPreset = selectedAspectPreset,
                    videoAspect = videoAspect,
                    enabled = !isExporting,
                    onCropChanged = { updated ->
                        cropRect = updated
                        if (selectedAspectPreset == CropAspectPreset.ORIGINAL && !updated.isFullFrame) {
                            selectedAspectPreset = CropAspectPreset.FREE
                        }
                    }
                )
            }
        }

        // Bottom Controls Sheet
        Surface(
            color = Color(0xFF131622),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Trim Section Header + Time Badges + Play/Pause Preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCut,
                            contentDescription = null,
                            tint = RecordCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.trimSection,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${strings.trimStartLabel} ${formatDurationMs(trimStartMs)}  •  ${strings.trimEndLabel} ${formatDurationMs(trimEndMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Surface(
                            onClick = {
                                val vv = videoViewRef ?: return@Surface
                                if (vv.isPlaying) {
                                    vv.pause()
                                    isPlaying = false
                                } else {
                                    if (currentPosMs < trimStartMs || currentPosMs >= trimEndMs - 100L) {
                                        vv.seekTo(trimStartMs.toInt())
                                    }
                                    vv.start()
                                    isPlaying = true
                                }
                            },
                            shape = CircleShape,
                            color = RecordCrimson,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("editor_play_pause_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = strings.play,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Filmstrip Thumbnail Bar + RangeSlider
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (timelineFrames.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black)
                        ) {
                            timelineFrames.forEach { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alpha = 0.65f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }

                    RangeSlider(
                        value = trimStartMs.toFloat()..trimEndMs.toFloat().coerceAtLeast(trimStartMs.toFloat() + 1f),
                        onValueChange = { range ->
                            val minGap = 500f.coerceAtMost(durationMs.toFloat() * 0.5f)
                            var s = range.start.coerceIn(0f, durationMs.toFloat())
                            var e = range.endInclusive.coerceIn(0f, durationMs.toFloat())
                            if (e - s < minGap) {
                                if (abs(s - trimStartMs) > abs(e - trimEndMs)) {
                                    s = (e - minGap).coerceAtLeast(0f)
                                } else {
                                    e = (s + minGap).coerceAtMost(durationMs.toFloat())
                                }
                            }
                            val startChanged = abs(s.toLong() - trimStartMs) > 20L
                            trimStartMs = s.toLong()
                            trimEndMs = e.toLong()
                            val seekTarget = if (startChanged) trimStartMs else (trimEndMs - 150L).coerceAtLeast(trimStartMs)
                            videoViewRef?.seekTo(seekTarget.toInt())
                        },
                        valueRange = 0f..durationMs.toFloat().coerceAtLeast(1000f),
                        enabled = !isExporting,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = RecordCrimson,
                            inactiveTrackColor = Color.Black.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_trim_range_slider")
                    )
                }

                // Crop Aspect Ratio Presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Crop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.cropSection,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CropAspectPreset.entries.forEach { preset ->
                            val label = when (preset) {
                                CropAspectPreset.ORIGINAL -> strings.cropOriginal
                                CropAspectPreset.FREE -> strings.cropFree
                                else -> preset.label
                            }
                            FilterChip(
                                selected = selectedAspectPreset == preset,
                                enabled = !isExporting,
                                onClick = { applyAspectPreset(preset) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("crop_preset_${preset.name.lowercase()}")
                            )
                        }
                    }
                }

                // Export Action / Progress Bar
                when (exportState) {
                    is VideoExportState.Exporting -> {
                        val pct = (exportState.progress * 100f).roundToInt().coerceIn(0, 100)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.exportingClip(pct),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White
                                )
                                OutlinedButton(
                                    onClick = onCancelExport,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.testTag("editor_cancel_export_button")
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
                            LinearProgressIndicator(
                                progress = { exportState.progress.coerceIn(0f, 1f) },
                                color = RecordCrimson,
                                trackColor = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }

                    VideoExportState.Idle -> {
                        Button(
                            onClick = { onExport(trimStartMs, trimEndMs, cropRect) },
                            enabled = clippedDurationMs >= 500L,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RecordCrimson,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("editor_export_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.exportClip,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveCropOverlay(
    cropRect: NormalizedCropRect,
    aspectPreset: CropAspectPreset,
    videoAspect: Float,
    enabled: Boolean,
    onCropChanged: (NormalizedCropRect) -> Unit
) {
    val currentCrop by rememberUpdatedState(cropRect)
    val currentPreset by rememberUpdatedState(aspectPreset)
    val currentEnabled by rememberUpdatedState(enabled)
    val touchRadiusPx = with(LocalDensity.current) { 30.dp.toPx() }
    var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(videoAspect) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        if (!currentEnabled) {
                            activeHandle = CropDragHandle.NONE
                            return@detectDragGestures
                        }
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val r = currentCrop
                        val leftPx = r.left * w
                        val topPx = r.top * h
                        val rightPx = r.right * w
                        val bottomPx = r.bottom * h

                        val dTL = hypot(startOffset.x - leftPx, startOffset.y - topPx)
                        val dTR = hypot(startOffset.x - rightPx, startOffset.y - topPx)
                        val dBL = hypot(startOffset.x - leftPx, startOffset.y - bottomPx)
                        val dBR = hypot(startOffset.x - rightPx, startOffset.y - bottomPx)

                        val minCorner = minOf(dTL, dTR, dBL, dBR)
                        activeHandle = when {
                            minCorner <= touchRadiusPx -> when (minCorner) {
                                dTL -> CropDragHandle.TOP_LEFT
                                dTR -> CropDragHandle.TOP_RIGHT
                                dBL -> CropDragHandle.BOTTOM_LEFT
                                else -> CropDragHandle.BOTTOM_RIGHT
                            }
                            startOffset.x in leftPx..rightPx && startOffset.y in topPx..bottomPx ->
                                CropDragHandle.MOVE_BOX
                            else -> CropDragHandle.NONE
                        }
                    },
                    onDragEnd = { activeHandle = CropDragHandle.NONE },
                    onDragCancel = { activeHandle = CropDragHandle.NONE },
                    onDrag = { change, dragAmount ->
                        if (!currentEnabled || activeHandle == CropDragHandle.NONE) return@detectDragGestures
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val dx = dragAmount.x / w
                        val dy = dragAmount.y / h
                        val minSpan = 0.2f
                        val r = currentCrop
                        val lockedRatio = currentPreset.ratio?.let { it / videoAspect }

                        val next = when (activeHandle) {
                            CropDragHandle.MOVE_BOX -> {
                                val boxW = r.right - r.left
                                val boxH = r.bottom - r.top
                                val newLeft = (r.left + dx).coerceIn(0f, 1f - boxW)
                                val newTop = (r.top + dy).coerceIn(0f, 1f - boxH)
                                NormalizedCropRect(newLeft, newTop, newLeft + boxW, newTop + boxH)
                            }
                            CropDragHandle.TOP_LEFT -> {
                                var newL = (r.left + dx).coerceIn(0f, r.right - minSpan)
                                var newT = (r.top + dy).coerceIn(0f, r.bottom - minSpan)
                                if (lockedRatio != null) {
                                    val candidateH = ((r.right - newL) / lockedRatio).coerceAtLeast(minSpan)
                                    if (r.bottom - candidateH >= 0f) {
                                        newT = r.bottom - candidateH
                                    } else {
                                        newT = 0f
                                        newL = (r.right - r.bottom * lockedRatio).coerceIn(0f, r.right - minSpan)
                                    }
                                }
                                r.copy(left = newL, top = newT)
                            }
                            CropDragHandle.TOP_RIGHT -> {
                                var newR = (r.right + dx).coerceIn(r.left + minSpan, 1f)
                                var newT = (r.top + dy).coerceIn(0f, r.bottom - minSpan)
                                if (lockedRatio != null) {
                                    val candidateH = ((newR - r.left) / lockedRatio).coerceAtLeast(minSpan)
                                    if (r.bottom - candidateH >= 0f) {
                                        newT = r.bottom - candidateH
                                    } else {
                                        newT = 0f
                                        newR = (r.left + r.bottom * lockedRatio).coerceIn(r.left + minSpan, 1f)
                                    }
                                }
                                r.copy(right = newR, top = newT)
                            }
                            CropDragHandle.BOTTOM_LEFT -> {
                                var newL = (r.left + dx).coerceIn(0f, r.right - minSpan)
                                var newB = (r.bottom + dy).coerceIn(r.top + minSpan, 1f)
                                if (lockedRatio != null) {
                                    val candidateH = ((r.right - newL) / lockedRatio).coerceAtLeast(minSpan)
                                    if (r.top + candidateH <= 1f) {
                                        newB = r.top + candidateH
                                    } else {
                                        newB = 1f
                                        newL = (r.right - (1f - r.top) * lockedRatio).coerceIn(0f, r.right - minSpan)
                                    }
                                }
                                r.copy(left = newL, bottom = newB)
                            }
                            CropDragHandle.BOTTOM_RIGHT -> {
                                var newR = (r.right + dx).coerceIn(r.left + minSpan, 1f)
                                var newB = (r.bottom + dy).coerceIn(r.top + minSpan, 1f)
                                if (lockedRatio != null) {
                                    val candidateH = ((newR - r.left) / lockedRatio).coerceAtLeast(minSpan)
                                    if (r.top + candidateH <= 1f) {
                                        newB = r.top + candidateH
                                    } else {
                                        newB = 1f
                                        newR = (r.left + (1f - r.top) * lockedRatio).coerceIn(r.left + minSpan, 1f)
                                    }
                                }
                                r.copy(right = newR, bottom = newB)
                            }
                            CropDragHandle.NONE -> r
                        }
                        onCropChanged(next)
                    }
                )
            }
    ) {
        val left = cropRect.left * size.width
        val top = cropRect.top * size.height
        val right = cropRect.right * size.width
        val bottom = cropRect.bottom * size.height

        // Scrim outside crop region using EvenOdd path
        val scrimPath = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRect(Rect(left, top, right, bottom))
        }
        drawPath(
            path = scrimPath,
            color = Color.Black.copy(alpha = 0.56f)
        )

        // Subtle rule-of-thirds grid lines inside crop frame
        val boxW = right - left
        val boxH = bottom - top
        val gridColor = Color.White.copy(alpha = 0.25f)
        for (i in 1..2) {
            val gx = left + boxW * (i / 3f)
            drawLine(gridColor, Offset(gx, top), Offset(gx, bottom), strokeWidth = 1.dp.toPx())
            val gy = top + boxH * (i / 3f)
            drawLine(gridColor, Offset(left, gy), Offset(right, gy), strokeWidth = 1.dp.toPx())
        }

        // Crop border
        drawRect(
            color = Color.White.copy(alpha = 0.9f),
            topLeft = Offset(left, top),
            size = Size(boxW, boxH),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
        )

        // Corner L-brackets
        val arm = 18.dp.toPx().coerceAtMost(minOf(boxW, boxH) * 0.35f)
        val bracketStroke = 3.5.dp.toPx()
        val bracketColor = RecordCrimson
        // Top-Left
        drawLine(bracketColor, Offset(left, top), Offset(left + arm, top), bracketStroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(left, top), Offset(left, top + arm), bracketStroke, StrokeCap.Round)
        // Top-Right
        drawLine(bracketColor, Offset(right, top), Offset(right - arm, top), bracketStroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(right, top), Offset(right, top + arm), bracketStroke, StrokeCap.Round)
        // Bottom-Left
        drawLine(bracketColor, Offset(left, bottom), Offset(left + arm, bottom), bracketStroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(left, bottom), Offset(left, bottom - arm), bracketStroke, StrokeCap.Round)
        // Bottom-Right
        drawLine(bracketColor, Offset(right, bottom), Offset(right - arm, bottom), bracketStroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(right, bottom), Offset(right, bottom - arm), bracketStroke, StrokeCap.Round)
    }
}
