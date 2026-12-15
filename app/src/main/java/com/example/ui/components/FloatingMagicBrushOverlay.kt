package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.MagicBrushColor
import com.example.model.MagicBrushSize
import com.example.model.MagicBrushStyle
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimaryDark
import com.example.ui.theme.TextSecondaryDark
import com.example.util.AppStrings
import com.example.util.magicBrushStyleLabel
import kotlin.math.roundToInt

private class ComposeBrushStroke(
    val path: Path,
    val color: Color,
    val widthPx: Float,
    val style: MagicBrushStyle
)

@Composable
fun FloatingMagicBrushOverlay(
    initialStyle: MagicBrushStyle,
    strings: AppStrings,
    onStyleChanged: (MagicBrushStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var isExpanded by remember { mutableStateOf(false) }
    var isDrawingActive by remember { mutableStateOf(false) }
    var activeStyle by remember(initialStyle) { mutableStateOf(initialStyle) }
    var activeColor by remember { mutableStateOf(MagicBrushColor.CRIMSON) }
    var activeSize by remember { mutableStateOf(MagicBrushSize.MEDIUM) }

    val strokes = remember { mutableStateListOf<ComposeBrushStroke>() }
    var redrawTick by remember { mutableIntStateOf(0) }

    val latestStyle by rememberUpdatedState(activeStyle)
    val latestColor by rememberUpdatedState(activeColor)
    val latestSize by rememberUpdatedState(activeSize)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }

        // Fullscreen Annotation Canvas (only captures touches when Drawing Mode is ON)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isDrawingActive) {
                        Modifier.pointerInput(Unit) {
                            var activePath: Path? = null
                            var lastPoint = Offset.Zero
                            detectDragGestures(
                                onDragStart = { start ->
                                    val path = Path().apply {
                                        moveTo(start.x, start.y)
                                        lineTo(start.x + 0.2f, start.y + 0.2f)
                                    }
                                    activePath = path
                                    lastPoint = start
                                    strokes.add(
                                        ComposeBrushStroke(
                                            path = path,
                                            color = Color(latestColor.argb),
                                            widthPx = with(density) { latestSize.dp.dp.toPx() },
                                            style = latestStyle
                                        )
                                    )
                                    redrawTick++
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val path = activePath ?: return@detectDragGestures
                                    val next = lastPoint + dragAmount
                                    val mid = Offset(
                                        (lastPoint.x + next.x) / 2f,
                                        (lastPoint.y + next.y) / 2f
                                    )
                                    path.quadraticTo(lastPoint.x, lastPoint.y, mid.x, mid.y)
                                    lastPoint = next
                                    redrawTick++
                                },
                                onDragEnd = {
                                    activePath?.lineTo(lastPoint.x, lastPoint.y)
                                    activePath = null
                                    redrawTick++
                                },
                                onDragCancel = {
                                    activePath = null
                                    redrawTick++
                                }
                            )
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            // Read redrawTick to invalidate on live path updates
            @Suppress("UNUSED_EXPRESSION")
            redrawTick

            for (stroke in strokes) {
                when (stroke.style) {
                    MagicBrushStyle.MAGIC_GLOW -> {
                        drawPath(
                            path = stroke.path,
                            color = stroke.color.copy(alpha = 0.34f),
                            style = Stroke(
                                width = stroke.widthPx * 2.5f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        drawPath(
                            path = stroke.path,
                            color = stroke.color.copy(alpha = 0.96f),
                            style = Stroke(
                                width = stroke.widthPx,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        drawPath(
                            path = stroke.path,
                            color = Color.White.copy(alpha = 0.72f),
                            style = Stroke(
                                width = (stroke.widthPx * 0.35f).coerceAtLeast(2f),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                    MagicBrushStyle.HIGHLIGHTER -> {
                        drawPath(
                            path = stroke.path,
                            color = stroke.color.copy(alpha = 0.38f),
                            style = Stroke(
                                width = stroke.widthPx * 2.6f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                    MagicBrushStyle.PEN -> {
                        drawPath(
                            path = stroke.path,
                            color = stroke.color,
                            style = Stroke(
                                width = stroke.widthPx,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }

        // Draggable Floating Bubble / Dock Toolbar
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(14.dp)
        ) {
            val bubblePx = with(density) { 54.dp.toPx() }
            var offsetX by remember(maxWidthPx) {
                mutableFloatStateOf(0f)
            }
            var offsetY by remember(maxHeightPx) {
                mutableFloatStateOf((maxHeightPx * 0.42f).coerceIn(0f, (maxHeightPx - bubblePx * 2f).coerceAtLeast(0f)))
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                    .pointerInput(maxWidthPx, maxHeightPx) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val boundW = (maxWidthPx - bubblePx * 1.5f).coerceAtLeast(0f)
                            val boundH = (maxHeightPx - bubblePx * 2.5f).coerceAtLeast(0f)
                            offsetX = (offsetX + dragAmount.x).coerceIn(0f, boundW)
                            offsetY = (offsetY + dragAmount.y).coerceIn(0f, boundH)
                        }
                    }
            ) {
                if (!isExpanded) {
                    Surface(
                        onClick = {
                            isExpanded = true
                            isDrawingActive = true
                        },
                        shape = CircleShape,
                        color = StudioSurface.copy(alpha = 0.94f),
                        border = BorderStroke(
                            width = 2.5.dp,
                            color = if (isDrawingActive) Color(activeColor.argb) else MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier
                            .size(54.dp)
                            .shadow(12.dp, CircleShape)
                            .testTag("in_app_magic_brush_bubble")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Brush,
                                contentDescription = strings.magicBrushQuickToggle,
                                tint = if (isDrawingActive) Color(activeColor.argb) else TextPrimaryDark,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = StudioSurface.copy(alpha = 0.95f),
                        border = BorderStroke(1.dp, StudioOutline),
                        modifier = Modifier
                            .shadow(16.dp, RoundedCornerShape(22.dp))
                            .testTag("in_app_magic_brush_dock")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Top Action Row: Draw Toggle, Size, Undo, Clear, Collapse
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    onClick = { isDrawingActive = !isDrawingActive },
                                    shape = RoundedCornerShape(50),
                                    color = if (isDrawingActive) {
                                        Color(activeColor.argb)
                                    } else {
                                        StudioSurfaceElevated
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("magic_brush_draw_toggle")
                                ) {
                                    Text(
                                        text = if (isDrawingActive) strings.magicBrushDrawOn else strings.magicBrushDrawOff,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isDrawingActive && activeColor == MagicBrushColor.WHITE) {
                                            Color.Black
                                        } else if (isDrawingActive) {
                                            Color.White
                                        } else {
                                            TextSecondaryDark
                                        },
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }

                                val sizeBadge = when (activeSize) {
                                    MagicBrushSize.THIN -> "S"
                                    MagicBrushSize.MEDIUM -> "M"
                                    MagicBrushSize.THICK -> "L"
                                }
                                Surface(
                                    onClick = {
                                        val entries = MagicBrushSize.entries
                                        activeSize = entries[(entries.indexOf(activeSize) + 1) % entries.size]
                                    },
                                    shape = CircleShape,
                                    color = StudioSurfaceElevated,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("magic_brush_size_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = sizeBadge,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimaryDark
                                        )
                                    }
                                }

                                Surface(
                                    onClick = {
                                        if (strokes.isNotEmpty()) {
                                            strokes.removeAt(strokes.lastIndex)
                                            redrawTick++
                                        }
                                    },
                                    shape = CircleShape,
                                    color = StudioSurfaceElevated,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("magic_brush_undo_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                                            contentDescription = strings.magicBrushUndo,
                                            tint = if (strokes.isNotEmpty()) TextPrimaryDark else TextSecondaryDark.copy(alpha = 0.45f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Surface(
                                    onClick = {
                                        strokes.clear()
                                        redrawTick++
                                    },
                                    shape = CircleShape,
                                    color = StudioSurfaceElevated,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("magic_brush_clear_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteSweep,
                                            contentDescription = strings.magicBrushClear,
                                            tint = if (strokes.isNotEmpty()) TextPrimaryDark else TextSecondaryDark.copy(alpha = 0.45f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Surface(
                                    onClick = {
                                        isExpanded = false
                                        isDrawingActive = false
                                    },
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("magic_brush_collapse_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = strings.cancel,
                                            tint = TextPrimaryDark,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            // Brush Modes Row
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MagicBrushStyle.entries.forEach { style ->
                                    val selected = activeStyle == style
                                    val icon = when (style) {
                                        MagicBrushStyle.MAGIC_GLOW -> Icons.Rounded.AutoFixHigh
                                        MagicBrushStyle.HIGHLIGHTER -> Icons.Rounded.Highlight
                                        MagicBrushStyle.PEN -> Icons.Rounded.Edit
                                    }
                                    Surface(
                                        onClick = {
                                            activeStyle = style
                                            onStyleChanged(style)
                                            if (!isDrawingActive) isDrawingActive = true
                                        },
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            StudioSurfaceElevated
                                        },
                                        modifier = Modifier.testTag("magic_brush_style_${style.name.lowercase()}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (selected) Color.White else TextSecondaryDark,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = strings.magicBrushStyleLabel(style),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (selected) Color.White else TextSecondaryDark
                                            )
                                        }
                                    }
                                }
                            }

                            // Color Swatches Row
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MagicBrushColor.entries.forEach { colorOption ->
                                    val selected = activeColor == colorOption
                                    Surface(
                                        onClick = {
                                            activeColor = colorOption
                                            if (!isDrawingActive) isDrawingActive = true
                                        },
                                        shape = CircleShape,
                                        color = Color(colorOption.argb),
                                        border = BorderStroke(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.3f)
                                        ),
                                        modifier = Modifier
                                            .size(28.dp)
                                            .testTag("magic_brush_color_${colorOption.name.lowercase()}")
                                    ) {}
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
