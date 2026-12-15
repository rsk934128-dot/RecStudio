package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VideoCameraFront
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.AudioSourceOption
import com.example.model.CloudSyncState
import com.example.model.CloudUser
import com.example.model.CountdownOption
import com.example.model.FacecamShape
import com.example.model.FacecamSize
import com.example.model.FrameRate
import com.example.model.MagicBrushStyle
import com.example.model.RecorderSettings
import com.example.model.RecordingOrientation
import com.example.model.ShakeSensitivity
import com.example.model.StudioQualityPreset
import com.example.model.VideoBackupRecord
import com.example.model.VideoBitrate
import com.example.model.VideoResolution
import com.example.model.WatermarkMode
import com.example.model.WatermarkOpacity
import com.example.model.WatermarkPosition
import com.example.model.WatermarkSize
import com.example.model.WatermarkTextStyle
import com.example.ui.components.CloudBackupSection
import com.example.ui.components.WatermarkSettingsSection
import com.example.util.AppStrings
import com.example.util.audioDescription
import com.example.util.audioLabel
import com.example.util.countdownLabel
import com.example.util.facecamShapeLabel
import com.example.util.facecamSizeLabel
import com.example.util.magicBrushStyleLabel
import com.example.util.orientationLabel
import com.example.util.presetDesc
import com.example.util.presetTitle
import com.example.util.themeLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: RecorderSettings,
    strings: AppStrings,
    hasCameraPermission: Boolean,
    hasOverlayPermission: Boolean,
    onApplyQualityPreset: (StudioQualityPreset) -> Unit,
    onSelectResolution: (VideoResolution) -> Unit,
    onSelectFrameRate: (FrameRate) -> Unit,
    onSelectBitrate: (VideoBitrate) -> Unit,
    onSelectAudio: (AudioSourceOption) -> Unit,
    onToggleFacecam: (Boolean) -> Unit,
    onSelectFacecamFront: (Boolean) -> Unit,
    onSelectFacecamShape: (FacecamShape) -> Unit,
    onSelectFacecamSize: (FacecamSize) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onToggleMagicBrush: (Boolean) -> Unit,
    onSelectMagicBrushStyle: (MagicBrushStyle) -> Unit,
    onSelectOrientation: (RecordingOrientation) -> Unit,
    onSelectCountdown: (CountdownOption) -> Unit,
    onToggleMinimizeOnStart: (Boolean) -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    cloudUser: CloudUser?,
    cloudBackups: List<VideoBackupRecord>,
    cloudSyncState: CloudSyncState,
    isSigningIn: Boolean,
    pendingBackupCount: Int,
    onCloudSignIn: () -> Unit,
    onCloudSignOut: () -> Unit,
    onToggleAutoCloudSync: (Boolean) -> Unit,
    onBackupAllToCloud: () -> Unit,
    onRestoreCloudBackup: (VideoBackupRecord) -> Unit,
    onDeleteCloudBackup: (VideoBackupRecord) -> Unit,
    onToggleWatermark: (Boolean) -> Unit,
    onSelectWatermarkMode: (WatermarkMode) -> Unit,
    onUpdateWatermarkText: (String) -> Unit,
    onPickWatermarkImage: () -> Unit,
    onClearWatermarkImage: () -> Unit,
    onSelectWatermarkStyle: (WatermarkTextStyle) -> Unit,
    onSelectWatermarkPosition: (WatermarkPosition) -> Unit,
    onSelectWatermarkSize: (WatermarkSize) -> Unit,
    onSelectWatermarkOpacity: (WatermarkOpacity) -> Unit,
    onToggleShakeToStop: (Boolean) -> Unit,
    onSelectShakeSensitivity: (ShakeSensitivity) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Studio Quality Presets Card
            val activePreset = settings.activeQualityPreset
            SettingsGroupCard(
                title = strings.qualityPresetsTitle,
                icon = Icons.Rounded.AutoAwesome,
                trailingBadge = activePreset?.let { strings.presetTitle(it) } ?: strings.customProfileBadge
            ) {
                Text(
                    text = strings.qualityPresetsSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioQualityPreset.entries.forEach { preset ->
                        val selected = activePreset == preset
                        QualityPresetRowCard(
                            preset = preset,
                            selected = selected,
                            strings = strings,
                            onClick = { onApplyQualityPreset(preset) }
                        )
                    }
                }
            }

            // Video & Audio Quality Group
            SettingsGroupCard(
                title = strings.videoSettingsGroup,
                icon = Icons.Rounded.HighQuality
            ) {
                SettingChipGroup(label = strings.resolution) {
                    VideoResolution.entries.forEach { res ->
                        FilterChip(
                            selected = settings.resolution == res,
                            onClick = { onSelectResolution(res) },
                            label = { Text(res.label) },
                            modifier = Modifier.testTag("settings_res_${res.label}")
                        )
                    }
                }

                SettingChipGroup(label = strings.frameRate) {
                    FrameRate.entries.forEach { fps ->
                        FilterChip(
                            selected = settings.frameRate == fps,
                            onClick = { onSelectFrameRate(fps) },
                            label = { Text("${fps.fps} FPS") },
                            modifier = Modifier.testTag("settings_fps_${fps.fps}")
                        )
                    }
                }

                SettingChipGroup(label = strings.bitrate) {
                    VideoBitrate.entries.forEach { bitrate ->
                        FilterChip(
                            selected = settings.bitrate == bitrate,
                            onClick = { onSelectBitrate(bitrate) },
                            label = { Text(bitrate.label) },
                            modifier = Modifier.testTag("settings_bitrate_${bitrate.name.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Audio Recording Source Selector
                val supportsInternalAudio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = strings.audio,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    val orderedOptions = listOf(
                        AudioSourceOption.INTERNAL,
                        AudioSourceOption.MICROPHONE,
                        AudioSourceOption.BOTH,
                        AudioSourceOption.MUTE
                    )
                    orderedOptions.forEach { audioOption ->
                        val isInternalOption = audioOption == AudioSourceOption.INTERNAL || audioOption == AudioSourceOption.BOTH
                        val optionEnabled = !isInternalOption || supportsInternalAudio
                        AudioSourceOptionRow(
                            option = audioOption,
                            selected = settings.audioSource == audioOption,
                            enabled = optionEnabled,
                            strings = strings,
                            onClick = { onSelectAudio(audioOption) }
                        )
                    }

                    if (!supportsInternalAudio) {
                        Text(
                            text = strings.audioAndroid10Note,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Floating Facecam Overlay Group
            val facecamActive = settings.facecamEnabled && hasCameraPermission
            SettingsGroupCard(
                title = strings.facecamGroupTitle,
                icon = Icons.Rounded.VideoCameraFront
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.facecamToggleTitle,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.facecamToggleDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = facecamActive,
                        onCheckedChange = onToggleFacecam,
                        modifier = Modifier.testTag("settings_facecam_switch")
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = null,
                                tint = if (hasOverlayPermission) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = strings.facecamOverlayPermTitle,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = if (hasOverlayPermission) {
                                        strings.facecamOverlayGranted
                                    } else {
                                        strings.facecamOverlayNeeded
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (hasOverlayPermission) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                OutlinedButton(
                                    onClick = onRequestOverlayPermission,
                                    modifier = Modifier.testTag("settings_overlay_perm_button")
                                ) {
                                    Text(strings.facecamOverlayAction)
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = facecamActive) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        SettingChipGroup(
                            label = strings.facecamCameraLens,
                            leadingIcon = Icons.Rounded.Cameraswitch
                        ) {
                            FilterChip(
                                selected = settings.facecamUseFrontCamera,
                                onClick = { onSelectFacecamFront(true) },
                                label = { Text(strings.facecamFront) },
                                modifier = Modifier.testTag("settings_facecam_front")
                            )
                            FilterChip(
                                selected = !settings.facecamUseFrontCamera,
                                onClick = { onSelectFacecamFront(false) },
                                label = { Text(strings.facecamBack) },
                                modifier = Modifier.testTag("settings_facecam_back")
                            )
                        }

                        SettingChipGroup(label = strings.facecamShapeLabel) {
                            FacecamShape.entries.forEach { shape ->
                                FilterChip(
                                    selected = settings.facecamShape == shape,
                                    onClick = { onSelectFacecamShape(shape) },
                                    label = { Text(strings.facecamShapeLabel(shape)) },
                                    modifier = Modifier.testTag("settings_facecam_shape_${shape.name.lowercase()}")
                                )
                            }
                        }

                        SettingChipGroup(label = strings.facecamSizeLabel) {
                            FacecamSize.entries.forEach { sizeOpt ->
                                FilterChip(
                                    selected = settings.facecamSize == sizeOpt,
                                    onClick = { onSelectFacecamSize(sizeOpt) },
                                    label = { Text(strings.facecamSizeLabel(sizeOpt)) },
                                    modifier = Modifier.testTag("settings_facecam_size_${sizeOpt.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }

            // Magic Brush Annotation Group
            SettingsGroupCard(
                title = strings.magicBrushGroupTitle,
                icon = Icons.Rounded.Brush
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = strings.magicBrushToggleTitle,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.magicBrushToggleDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.magicBrushEnabled,
                        onCheckedChange = onToggleMagicBrush,
                        modifier = Modifier.testTag("settings_magic_brush_switch")
                    )
                }

                AnimatedVisibility(visible = settings.magicBrushEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        SettingChipGroup(label = strings.magicBrushStyleLabel) {
                            MagicBrushStyle.entries.forEach { brushStyle ->
                                FilterChip(
                                    selected = settings.magicBrushStyle == brushStyle,
                                    onClick = { onSelectMagicBrushStyle(brushStyle) },
                                    label = { Text(strings.magicBrushStyleLabel(brushStyle)) },
                                    modifier = Modifier.testTag("settings_brush_style_${brushStyle.name.lowercase()}")
                                )
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !hasOverlayPermission) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = strings.magicBrushOverlayHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(
                                        onClick = onRequestOverlayPermission,
                                        modifier = Modifier.testTag("settings_brush_overlay_button")
                                    ) {
                                        Text(strings.facecamOverlayAction)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Capture Behavior Group
            SettingsGroupCard(
                title = strings.captureBehaviorGroup,
                icon = Icons.Rounded.Tune
            ) {
                SettingChipGroup(
                    label = strings.countdown,
                    leadingIcon = Icons.Rounded.Timer
                ) {
                    CountdownOption.entries.forEach { opt ->
                        FilterChip(
                            selected = settings.countdown == opt,
                            onClick = { onSelectCountdown(opt) },
                            label = { Text(strings.countdownLabel(opt)) },
                            modifier = Modifier.testTag("settings_countdown_${opt.seconds}")
                        )
                    }
                }

                SettingChipGroup(label = strings.orientation) {
                    RecordingOrientation.entries.forEach { orient ->
                        FilterChip(
                            selected = settings.orientation == orient,
                            onClick = { onSelectOrientation(orient) },
                            label = { Text(strings.orientationLabel(orient)) },
                            modifier = Modifier.testTag("settings_orient_${orient.name.lowercase()}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = strings.minimizeOnStart,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.minimizeOnStartDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.minimizeOnStart,
                        onCheckedChange = onToggleMinimizeOnStart,
                        modifier = Modifier.testTag("settings_minimize_switch")
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val context = LocalContext.current
                val hasAccelerometer = remember(context) {
                    val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
                    manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Vibration,
                            contentDescription = null,
                            tint = if (settings.shakeToStopEnabled && hasAccelerometer) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = strings.shakeToStopTitle,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (hasAccelerometer) strings.shakeToStopDesc else strings.shakeNoSensorNote,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = settings.shakeToStopEnabled && hasAccelerometer,
                        enabled = hasAccelerometer,
                        onCheckedChange = onToggleShakeToStop,
                        modifier = Modifier.testTag("settings_shake_to_stop_switch")
                    )
                }

                AnimatedVisibility(visible = settings.shakeToStopEnabled && hasAccelerometer) {
                    SettingChipGroup(label = strings.shakeSensitivityLabel) {
                        ShakeSensitivity.entries.forEach { sensitivity ->
                            val label = when (sensitivity) {
                                ShakeSensitivity.GENTLE -> strings.shakeGentle
                                ShakeSensitivity.NORMAL -> strings.shakeNormal
                                ShakeSensitivity.FIRM -> strings.shakeFirm
                            }
                            FilterChip(
                                selected = settings.shakeSensitivity == sensitivity,
                                onClick = { onSelectShakeSensitivity(sensitivity) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("settings_shake_sensitivity_${sensitivity.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Appearance & Language Group
            SettingsGroupCard(
                title = strings.appearanceGroup,
                icon = Icons.Rounded.Palette
            ) {
                SettingChipGroup(label = strings.theme) {
                    AppThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            label = { Text(strings.themeLabel(mode)) },
                            modifier = Modifier.testTag("settings_theme_${mode.name.lowercase()}")
                        )
                    }
                }

                SettingChipGroup(
                    label = strings.languageLabel,
                    leadingIcon = Icons.Rounded.Language
                ) {
                    FilterChip(
                        selected = settings.language == AppLanguage.BENGALI,
                        onClick = { onSelectLanguage(AppLanguage.BENGALI) },
                        label = { Text("বাংলা") },
                        modifier = Modifier.testTag("settings_lang_bn")
                    )
                    FilterChip(
                        selected = settings.language == AppLanguage.ENGLISH,
                        onClick = { onSelectLanguage(AppLanguage.ENGLISH) },
                        label = { Text("English") },
                        modifier = Modifier.testTag("settings_lang_en")
                    )
                }
            }

            // Custom Watermark Branding Card
            WatermarkSettingsSection(
                settings = settings,
                strings = strings,
                onToggleEnabled = onToggleWatermark,
                onSelectMode = onSelectWatermarkMode,
                onUpdateText = onUpdateWatermarkText,
                onPickImage = onPickWatermarkImage,
                onClearImage = onClearWatermarkImage,
                onSelectStyle = onSelectWatermarkStyle,
                onSelectPosition = onSelectWatermarkPosition,
                onSelectSize = onSelectWatermarkSize,
                onSelectOpacity = onSelectWatermarkOpacity
            )

            // Cloud Backup & Sync Card
            CloudBackupSection(
                cloudUser = cloudUser,
                backups = cloudBackups,
                syncState = cloudSyncState,
                isSigningIn = isSigningIn,
                autoCloudSync = settings.autoCloudSync,
                pendingBackupCount = pendingBackupCount,
                strings = strings,
                onSignInClick = onCloudSignIn,
                onSignOutClick = onCloudSignOut,
                onToggleAutoSync = onToggleAutoCloudSync,
                onBackupAllClick = onBackupAllToCloud,
                onRestoreBackup = onRestoreCloudBackup,
                onDeleteBackup = onDeleteCloudBackup
            )

            // Storage Info Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = strings.storageInfoTitle,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = strings.storageInfoDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun QualityPresetRowCard(
    preset: StudioQualityPreset,
    selected: Boolean,
    strings: AppStrings,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_preset_${preset.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = strings.presetTitle(preset),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = strings.presetDesc(preset),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = if (selected) null else BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Text(
                        text = "${preset.resolution.label} • ${preset.frameRate.fps}fps • ${preset.bitrate.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    trailingBadge: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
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
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (trailingBadge != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(
                                text = trailingBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingChipGroup(
    label: String,
    leadingIcon: ImageVector? = null,
    chips: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips()
        }
    }
}

@Composable
private fun AudioSourceOptionRow(
    option: AudioSourceOption,
    selected: Boolean,
    enabled: Boolean,
    strings: AppStrings,
    onClick: () -> Unit
) {
    val icon = when (option) {
        AudioSourceOption.INTERNAL -> Icons.Rounded.VolumeUp
        AudioSourceOption.MICROPHONE -> Icons.Rounded.Mic
        AudioSourceOption.BOTH -> Icons.Rounded.RecordVoiceOver
        AudioSourceOption.MUTE -> Icons.Rounded.MicOff
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_audio_${option.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surface
                },
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = strings.audioLabel(option),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (!enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    } else if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = strings.audioDescription(option),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = if (enabled) 1f else 0.5f
                    )
                )
            }

            RadioButton(
                selected = selected,
                onClick = null,
                enabled = enabled
            )
        }
    }
}
