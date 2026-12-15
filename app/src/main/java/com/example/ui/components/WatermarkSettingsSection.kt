package com.example.ui.components

import android.graphics.BitmapFactory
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.RecorderSettings
import com.example.model.WatermarkMode
import com.example.model.WatermarkOpacity
import com.example.model.WatermarkPosition
import com.example.model.WatermarkSize
import com.example.model.WatermarkTextStyle
import com.example.util.AppStrings
import com.example.util.facecamSizeLabel
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WatermarkSettingsSection(
    settings: RecorderSettings,
    strings: AppStrings,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectMode: (WatermarkMode) -> Unit,
    onUpdateText: (String) -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onSelectStyle: (WatermarkTextStyle) -> Unit,
    onSelectPosition: (WatermarkPosition) -> Unit,
    onSelectSize: (WatermarkSize) -> Unit,
    onSelectOpacity: (WatermarkOpacity) -> Unit,
    modifier: Modifier = Modifier
) {
    val logoBitmap = remember(settings.watermarkImagePath) {
        val path = settings.watermarkImagePath
        if (path.isBlank() || !File(path).exists()) {
            null
        } else {
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card Header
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
                        imageVector = Icons.Rounded.BrandingWatermark,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = strings.watermarkGroupTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (settings.isWatermarkActive) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                            Text(
                                text = strings.watermarkBadgeActive,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Master Switch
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
                        text = strings.watermarkToggleTitle,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = strings.watermarkToggleDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.watermarkEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("settings_watermark_switch")
                )
            }

            AnimatedVisibility(visible = settings.watermarkEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Live Watermark Preview Canvas
                    Text(
                        text = strings.watermarkPreviewLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                    WatermarkLivePreviewStage(
                        settings = settings,
                        logoBitmap = logoBitmap
                    )

                    // Watermark Mode
                    WatermarkChipGroup(label = strings.watermarkModeLabel) {
                        WatermarkMode.entries.forEach { mode ->
                            val label = when (mode) {
                                WatermarkMode.TEXT_ONLY -> strings.watermarkModeText
                                WatermarkMode.IMAGE_ONLY -> strings.watermarkModeImage
                                WatermarkMode.TEXT_AND_IMAGE -> strings.watermarkModeBoth
                            }
                            FilterChip(
                                selected = settings.watermarkMode == mode,
                                onClick = { onSelectMode(mode) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("settings_watermark_mode_${mode.name.lowercase()}")
                            )
                        }
                    }

                    // Custom Text Input
                    if (settings.watermarkMode != WatermarkMode.IMAGE_ONLY) {
                        OutlinedTextField(
                            value = settings.watermarkText,
                            onValueChange = { onUpdateText(it.take(36)) },
                            label = { Text(strings.watermarkTextLabel) },
                            placeholder = { Text(strings.watermarkTextPlaceholder) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_watermark_text_input")
                        )
                    }

                    // Custom Image Picker Row
                    if (settings.watermarkMode != WatermarkMode.TEXT_ONLY) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    if (logoBitmap != null) {
                                        Image(
                                            bitmap = logoBitmap,
                                            contentDescription = strings.watermarkLogoLabel,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(4.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                        )
                                    } else {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Image,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = strings.watermarkLogoLabel,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = if (logoBitmap != null) strings.watermarkLogoSelected else strings.watermarkLogoNone,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                OutlinedButton(
                                    onClick = onPickImage,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("settings_watermark_pick_image")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (logoBitmap != null) strings.watermarkChangeLogo else strings.watermarkChooseLogo)
                                }

                                if (logoBitmap != null) {
                                    IconButton(
                                        onClick = onClearImage,
                                        modifier = Modifier.testTag("settings_watermark_clear_image")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = strings.watermarkClearLogo,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Badge Style
                    WatermarkChipGroup(label = strings.watermarkStyleLabel) {
                        WatermarkTextStyle.entries.forEach { style ->
                            val label = when (style) {
                                WatermarkTextStyle.GLASS_PILL -> strings.watermarkStyleGlass
                                WatermarkTextStyle.BOLD_OUTLINE -> strings.watermarkStyleOutline
                                WatermarkTextStyle.MINIMAL_SHADOW -> strings.watermarkStyleMinimal
                            }
                            FilterChip(
                                selected = settings.watermarkTextStyle == style,
                                onClick = { onSelectStyle(style) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("settings_watermark_style_${style.name.lowercase()}")
                            )
                        }
                    }

                    // Placement
                    WatermarkChipGroup(label = strings.watermarkPositionLabel) {
                        WatermarkPosition.entries.forEach { pos ->
                            val label = when (pos) {
                                WatermarkPosition.TOP_LEFT -> strings.watermarkPosTopLeft
                                WatermarkPosition.TOP_RIGHT -> strings.watermarkPosTopRight
                                WatermarkPosition.BOTTOM_LEFT -> strings.watermarkPosBottomLeft
                                WatermarkPosition.BOTTOM_RIGHT -> strings.watermarkPosBottomRight
                                WatermarkPosition.CENTER -> strings.watermarkPosCenter
                            }
                            FilterChip(
                                selected = settings.watermarkPosition == pos,
                                onClick = { onSelectPosition(pos) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("settings_watermark_pos_${pos.name.lowercase()}")
                            )
                        }
                    }

                    // Size
                    WatermarkChipGroup(label = strings.watermarkSizeLabel) {
                        WatermarkSize.entries.forEach { size ->
                            val label = when (size) {
                                WatermarkSize.SMALL -> strings.facecamSmall
                                WatermarkSize.MEDIUM -> strings.facecamMedium
                                WatermarkSize.LARGE -> strings.facecamLarge
                            }
                            FilterChip(
                                selected = settings.watermarkSize == size,
                                onClick = { onSelectSize(size) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("settings_watermark_size_${size.name.lowercase()}")
                            )
                        }
                    }

                    // Opacity
                    WatermarkChipGroup(label = strings.watermarkOpacityLabel) {
                        WatermarkOpacity.entries.forEach { opacity ->
                            FilterChip(
                                selected = settings.watermarkOpacity == opacity,
                                onClick = { onSelectOpacity(opacity) },
                                label = { Text("${opacity.percent}%") },
                                modifier = Modifier.testTag("settings_watermark_opacity_${opacity.percent}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WatermarkLivePreviewStage(
    settings: RecorderSettings,
    logoBitmap: androidx.compose.ui.graphics.ImageBitmap?
) {
    val alignment = when (settings.watermarkPosition) {
        WatermarkPosition.TOP_LEFT -> Alignment.TopStart
        WatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
        WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
        WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
        WatermarkPosition.CENTER -> Alignment.Center
    }

    val fontSize = when (settings.watermarkSize) {
        WatermarkSize.SMALL -> 11.sp
        WatermarkSize.MEDIUM -> 14.sp
        WatermarkSize.LARGE -> 17.sp
    }

    val logoSize = when (settings.watermarkSize) {
        WatermarkSize.SMALL -> 16.dp
        WatermarkSize.MEDIUM -> 22.dp
        WatermarkSize.LARGE -> 28.dp
    }

    val includeText = settings.watermarkMode != WatermarkMode.IMAGE_ONLY && settings.watermarkText.isNotBlank()
    val includeLogo = settings.watermarkMode != WatermarkMode.TEXT_ONLY && logoBitmap != null

    Surface(
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                )
                .padding(14.dp)
        ) {
            // Decorative backdrop icon representing screen content
            Icon(
                imageVector = Icons.Rounded.AutoFixHigh,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
            )

            if (includeText || includeLogo) {
                val badgeBg = if (settings.watermarkTextStyle == WatermarkTextStyle.GLASS_PILL) {
                    MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f)
                } else {
                    Color.Transparent
                }
                val badgeBorder = if (settings.watermarkTextStyle == WatermarkTextStyle.GLASS_PILL) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f))
                } else {
                    null
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg,
                    border = badgeBorder,
                    modifier = Modifier
                        .align(alignment)
                        .alpha(settings.watermarkOpacity.alpha)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (settings.watermarkTextStyle == WatermarkTextStyle.GLASS_PILL) 10.dp else 4.dp,
                            vertical = if (settings.watermarkTextStyle == WatermarkTextStyle.GLASS_PILL) 5.dp else 2.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (includeLogo && logoBitmap != null) {
                            Image(
                                bitmap = logoBitmap,
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(logoSize)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                        if (includeText) {
                            Text(
                                text = settings.watermarkText.trim(),
                                fontSize = fontSize,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    shadow = if (settings.watermarkTextStyle == WatermarkTextStyle.BOLD_OUTLINE) {
                                        Shadow(
                                            color = MaterialTheme.colorScheme.scrim,
                                            blurRadius = 6f
                                        )
                                    } else {
                                        Shadow(
                                            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.7f),
                                            blurRadius = 4f
                                        )
                                    }
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WatermarkChipGroup(
    label: String,
    chips: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips()
        }
    }
}
