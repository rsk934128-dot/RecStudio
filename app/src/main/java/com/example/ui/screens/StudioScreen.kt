package com.example.ui.screens

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AudioSourceOption
import com.example.model.FrameRate
import com.example.model.RecordedVideo
import com.example.model.RecorderSettings
import com.example.model.RecordingOrientation
import com.example.model.RecordingStatus
import com.example.model.VideoResolution
import com.example.ui.theme.AmberPause
import com.example.ui.theme.MintSignal
import com.example.ui.theme.RecordCrimson
import com.example.util.AppStrings
import com.example.util.audioLabel
import com.example.util.formatDurationMs
import com.example.util.formatFileSize
import com.example.util.orientationLabel

@Composable
fun StudioScreen(
    settings: RecorderSettings,
    status: RecordingStatus,
    latestVideo: RecordedVideo?,
    strings: AppStrings,
    loadThumbnail: suspend (android.net.Uri) -> Bitmap?,
    onStartCapture: () -> Unit,
    onStopCapture: () -> Unit,
    onPauseCapture: () -> Unit,
    onResumeCapture: () -> Unit,
    onCancelCountdown: () -> Unit,
    onSelectResolution: (VideoResolution) -> Unit,
    onSelectFrameRate: (FrameRate) -> Unit,
    onSelectAudio: (AudioSourceOption) -> Unit,
    onSelectOrientation: (RecordingOrientation) -> Unit,
    onToggleMagicBrush: (Boolean) -> Unit,
    onPlayVideo: (RecordedVideo) -> Unit,
    onViewAllRecordings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBusy = status !is RecordingStatus.Idle
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            StudioConsoleHeroCard(
                status = status,
                settings = settings,
                strings = strings,
                onStartCapture = onStartCapture,
                onStopCapture = onStopCapture,
                onPauseCapture = onPauseCapture,
                onResumeCapture = onResumeCapture,
                onCancelCountdown = onCancelCountdown
            )

            QuickSetupSection(
                settings = settings,
                enabled = !isBusy,
                strings = strings,
                onSelectResolution = onSelectResolution,
                onSelectFrameRate = onSelectFrameRate,
                onSelectAudio = onSelectAudio,
                onSelectOrientation = onSelectOrientation,
                onToggleMagicBrush = onToggleMagicBrush
            )

            if (latestVideo != null) {
                LatestRecordingCard(
                    video = latestVideo,
                    strings = strings,
                    loadThumbnail = loadThumbnail,
                    onPlay = { onPlayVideo(latestVideo) },
                    onViewAll = onViewAllRecordings
                )
            }

            // Helpful tip banner
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TipsAndUpdates,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = strings.studioTip,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun StudioConsoleHeroCard(
    status: RecordingStatus,
    settings: RecorderSettings,
    strings: AppStrings,
    onStartCapture: () -> Unit,
    onStopCapture: () -> Unit,
    onPauseCapture: () -> Unit,
    onResumeCapture: () -> Unit,
    onCancelCountdown: () -> Unit
) {
    val isLive = status is RecordingStatus.Recording && !status.isPaused
    val isPaused = status is RecordingStatus.Recording && status.isPaused
    val isCountdown = status is RecordingStatus.Countdown
    val isSaving = status is RecordingStatus.Saving

    val statusColor by animateColorAsState(
        targetValue = when {
            isLive -> RecordCrimson
            isPaused -> AmberPause
            isCountdown -> MaterialTheme.colorScheme.secondary
            isSaving -> MintSignal
            else -> MintSignal
        },
        label = "status_color"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse_rings")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_progress"
    )

    val innerButtonSize by animateDpAsState(
        targetValue = if (status is RecordingStatus.Recording) 34.dp else 44.dp,
        animationSpec = spring(),
        label = "inner_btn_size"
    )
    val innerCornerRadius by animateDpAsState(
        targetValue = if (status is RecordingStatus.Recording) 10.dp else 22.dp,
        animationSpec = spring(),
        label = "inner_btn_corner"
    )

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(
                    statusColor.copy(alpha = if (isLive) 0.65f else 0.28f),
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                )
            )
        ),
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            statusColor.copy(alpha = if (isLive) 0.16f else 0.08f),
                            Color.Transparent
                        ),
                        center = Offset(400f, 240f),
                        radius = 650f
                    )
                )
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Status Pill + Active Preset Summary
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = statusColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = when (status) {
                                    is RecordingStatus.Idle -> strings.readyToRecord
                                    is RecordingStatus.Countdown -> strings.countdownStarting(status.remainingSeconds)
                                    is RecordingStatus.Recording -> if (status.isPaused) strings.recordingPaused else strings.recordingLive
                                    is RecordingStatus.Saving -> strings.savingVideo
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = statusColor
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "${settings.resolution.label} • ${settings.frameRate.fps}fps",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Big Timer Readout
                AnimatedContent(
                    targetState = when (status) {
                        is RecordingStatus.Idle -> "00:00"
                        is RecordingStatus.Countdown -> "0${status.remainingSeconds}"
                        is RecordingStatus.Recording -> formatDurationMs(status.elapsedMs)
                        is RecordingStatus.Saving -> "--:--"
                    },
                    label = "timer_display"
                ) { timerText ->
                    Text(
                        text = timerText,
                        style = MaterialTheme.typography.displayLarge,
                        color = if (isLive) RecordCrimson else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("studio_timer_text")
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Center Tactile Record / Stop Orb with animated concentric wave
                Box(
                    modifier = Modifier.size(132.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val baseRadius = size.minDimension * 0.36f
                        if (isLive) {
                            val expandingRadius = baseRadius + (size.minDimension * 0.18f * pulseProgress)
                            drawCircle(
                                color = RecordCrimson.copy(alpha = (1f - pulseProgress) * 0.42f),
                                radius = expandingRadius,
                                center = center
                            )
                        }
                        drawCircle(
                            color = statusColor.copy(alpha = 0.22f),
                            radius = size.minDimension * 0.44f,
                            center = center
                        )
                    }

                    Surface(
                        onClick = {
                            when (status) {
                                is RecordingStatus.Idle -> onStartCapture()
                                is RecordingStatus.Recording -> onStopCapture()
                                is RecordingStatus.Countdown -> onCancelCountdown()
                                is RecordingStatus.Saving -> {}
                            }
                        },
                        enabled = !isSaving,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = 3.dp,
                            color = if (status is RecordingStatus.Recording) RecordCrimson else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .size(92.dp)
                            .testTag("primary_record_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(innerButtonSize)
                                    .clip(RoundedCornerShape(innerCornerRadius))
                                    .background(
                                        if (isCountdown) MaterialTheme.colorScheme.secondary
                                        else RecordCrimson
                                    )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Action Row
                when (status) {
                    is RecordingStatus.Idle -> {
                        FilledTonalButton(
                            onClick = onStartCapture,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("start_record_cta")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FiberManualRecord,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.startRecording,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    is RecordingStatus.Countdown -> {
                        OutlinedButton(
                            onClick = onCancelCountdown,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("cancel_countdown_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.cancel)
                        }
                    }

                    is RecordingStatus.Recording -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = { if (status.isPaused) onResumeCapture() else onPauseCapture() },
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = if (status.isPaused) MintSignal.copy(alpha = 0.2f) else AmberPause.copy(alpha = 0.2f),
                                        contentColor = if (status.isPaused) MintSignal else AmberPause
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("pause_resume_button")
                                ) {
                                    Icon(
                                        imageVector = if (status.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (status.isPaused) strings.resume else strings.pause)
                                }

                                FilledTonalButton(
                                    onClick = onStopCapture,
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = RecordCrimson,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("stop_record_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.stopRecording)
                                }
                            }

                            if (settings.shakeToStopEnabled) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Vibration,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = strings.shakeActiveHint,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is RecordingStatus.Saving -> {
                        Text(
                            text = strings.savingVideo,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickSetupSection(
    settings: RecorderSettings,
    enabled: Boolean,
    strings: AppStrings,
    onSelectResolution: (VideoResolution) -> Unit,
    onSelectFrameRate: (FrameRate) -> Unit,
    onSelectAudio: (AudioSourceOption) -> Unit,
    onSelectOrientation: (RecordingOrientation) -> Unit,
    onToggleMagicBrush: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = strings.quickSetup,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        // Audio + Orientation quick toggles
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Audio row
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val headerIcon = when (settings.audioSource) {
                            AudioSourceOption.INTERNAL -> Icons.Rounded.VolumeUp
                            AudioSourceOption.MICROPHONE -> Icons.Rounded.Mic
                            AudioSourceOption.BOTH -> Icons.Rounded.RecordVoiceOver
                            AudioSourceOption.MUTE -> Icons.Rounded.MicOff
                        }
                        Icon(
                            imageVector = headerIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.audio,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val supportsInternalAudio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                        AudioSourceOption.entries.forEach { option ->
                            val selected = settings.audioSource == option
                            val optionSupported = supportsInternalAudio ||
                                (option != AudioSourceOption.INTERNAL && option != AudioSourceOption.BOTH)
                            val chipIcon = when (option) {
                                AudioSourceOption.INTERNAL -> Icons.Rounded.VolumeUp
                                AudioSourceOption.MICROPHONE -> Icons.Rounded.GraphicEq
                                AudioSourceOption.BOTH -> Icons.Rounded.RecordVoiceOver
                                AudioSourceOption.MUTE -> Icons.Rounded.MicOff
                            }
                            FilterChip(
                                selected = selected,
                                enabled = enabled && optionSupported,
                                onClick = { onSelectAudio(option) },
                                label = { Text(strings.audioLabel(option)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = chipIcon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("audio_chip_${option.name.lowercase()}")
                            )
                        }
                    }
                }

                // Resolution row
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AspectRatio,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.resolution,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoResolution.entries.forEach { res ->
                            FilterChip(
                                selected = settings.resolution == res,
                                enabled = enabled,
                                onClick = { onSelectResolution(res) },
                                label = { Text(res.label) },
                                modifier = Modifier.testTag("res_chip_${res.label}")
                            )
                        }
                    }
                }

                // FPS row
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.frameRate,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FrameRate.entries.forEach { fps ->
                            FilterChip(
                                selected = settings.frameRate == fps,
                                enabled = enabled,
                                onClick = { onSelectFrameRate(fps) },
                                label = { Text("${fps.fps} FPS") },
                                modifier = Modifier.testTag("fps_chip_${fps.fps}")
                            )
                        }
                    }
                }

                // Orientation row
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = strings.orientation,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecordingOrientation.entries.forEach { orient ->
                            FilterChip(
                                selected = settings.orientation == orient,
                                enabled = enabled,
                                onClick = { onSelectOrientation(orient) },
                                label = { Text(strings.orientationLabel(orient)) },
                                modifier = Modifier.testTag("orient_chip_${orient.name.lowercase()}")
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

                // Magic Brush Annotation Toggle Row (enabled both before and during recording)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (settings.magicBrushEnabled) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Brush,
                                    contentDescription = null,
                                    tint = if (settings.magicBrushEnabled) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = strings.magicBrushToggleTitle,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = strings.magicBrushToggleDesc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.magicBrushEnabled,
                        onCheckedChange = onToggleMagicBrush,
                        modifier = Modifier.testTag("studio_magic_brush_switch")
                    )
                }
            }
        }
    }
}

@Composable
private fun LatestRecordingCard(
    video: RecordedVideo,
    strings: AppStrings,
    loadThumbnail: suspend (android.net.Uri) -> Bitmap?,
    onPlay: () -> Unit,
    onViewAll: () -> Unit
) {
    var thumbnail by remember(video.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(video.uri) {
        thumbnail = loadThumbnail(video.uri)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.recentClip,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            TextButton(
                onClick = onViewAll,
                modifier = Modifier.testTag("studio_view_all_button")
            ) {
                Text(strings.viewAll)
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .clickable(onClick = onPlay)
                .testTag("latest_clip_card")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 96.dp, height = 64.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = thumbnail
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = video.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = strings.play,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = video.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${formatDurationMs(video.durationMs)} • ${formatFileSize(video.sizeBytes)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
