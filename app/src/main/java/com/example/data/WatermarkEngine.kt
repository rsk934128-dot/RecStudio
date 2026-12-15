package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.example.model.WatermarkMode
import com.example.model.WatermarkOpacity
import com.example.model.WatermarkPosition
import com.example.model.WatermarkSize
import com.example.model.WatermarkTextStyle
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

data class WatermarkConfig(
    val enabled: Boolean = false,
    val mode: WatermarkMode = WatermarkMode.TEXT_ONLY,
    val text: String = "RecStudio",
    val imagePath: String = "",
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val size: WatermarkSize = WatermarkSize.MEDIUM,
    val opacity: WatermarkOpacity = WatermarkOpacity.BALANCED,
    val textStyle: WatermarkTextStyle = WatermarkTextStyle.GLASS_PILL
) {
    val isActive: Boolean
        get() {
            if (!enabled) return false
            val hasText = text.isNotBlank()
            val hasImage = imagePath.isNotBlank() && File(imagePath).exists()
            return when (mode) {
                WatermarkMode.TEXT_ONLY -> hasText
                WatermarkMode.IMAGE_ONLY -> hasImage
                WatermarkMode.TEXT_AND_IMAGE -> hasText || hasImage
            }
        }
}

class WatermarkEngine(private val context: Context) {

    @OptIn(UnstableApi::class)
    suspend fun burnWatermarkToFile(
        sourceFile: File,
        destFile: File,
        videoWidth: Int,
        videoHeight: Int,
        config: WatermarkConfig
    ): Boolean {
        if (!config.isActive || !sourceFile.exists() || sourceFile.length() == 0L) {
            return false
        }

        val badgeBitmap = withContext(Dispatchers.Default) {
            renderWatermarkBadge(
                videoShortSide = min(videoWidth, videoHeight).coerceAtLeast(480),
                config = config
            )
        } ?: return false

        return withContext(Dispatchers.Main.immediate) {
            try {
                if (destFile.exists()) destFile.delete()

                val overlaySettings = buildOverlaySettings(config.position, config.opacity)
                val bitmapOverlay = BitmapOverlay.createStaticBitmapOverlay(badgeBitmap, overlaySettings)
                val overlayEffect = OverlayEffect(listOf(bitmapOverlay))
                val effects = Effects(emptyList(), listOf<Effect>(overlayEffect))

                val mediaItem = MediaItem.fromUri(Uri.fromFile(sourceFile))
                val editedItem = EditedMediaItem.Builder(mediaItem)
                    .setEffects(effects)
                    .build()

                suspendCancellableCoroutine { continuation ->
                    val listener = object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (continuation.isActive) {
                                continuation.resume(destFile.exists() && destFile.length() > 0L)
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            if (continuation.isActive) {
                                continuation.resume(false)
                            }
                        }
                    }

                    val transformer = Transformer.Builder(context)
                        .addListener(listener)
                        .build()

                    continuation.invokeOnCancellation {
                        runCatching { transformer.cancel() }
                    }

                    transformer.start(editedItem, destFile.absolutePath)
                }
            } catch (_: Exception) {
                false
            } finally {
                if (!badgeBitmap.isRecycled) {
                    badgeBitmap.recycle()
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildOverlaySettings(
        position: WatermarkPosition,
        opacity: WatermarkOpacity
    ): StaticOverlaySettings {
        val (bgX, bgY, ovX, ovY) = when (position) {
            WatermarkPosition.TOP_LEFT -> listOf(-0.92f, 0.92f, -1f, 1f)
            WatermarkPosition.TOP_RIGHT -> listOf(0.92f, 0.92f, 1f, 1f)
            WatermarkPosition.BOTTOM_LEFT -> listOf(-0.92f, -0.92f, -1f, -1f)
            WatermarkPosition.BOTTOM_RIGHT -> listOf(0.92f, -0.92f, 1f, -1f)
            WatermarkPosition.CENTER -> listOf(0f, 0f, 0f, 0f)
        }
        return StaticOverlaySettings.Builder()
            .setAlphaScale(opacity.alpha)
            .setBackgroundFrameAnchor(bgX, bgY)
            .setOverlayFrameAnchor(ovX, ovY)
            .build()
    }

    fun renderWatermarkBadge(videoShortSide: Int, config: WatermarkConfig): Bitmap? {
        val includeText = config.mode != WatermarkMode.IMAGE_ONLY && config.text.isNotBlank()
        val includeImage = config.mode != WatermarkMode.TEXT_ONLY &&
            config.imagePath.isNotBlank() &&
            File(config.imagePath).exists()

        if (!includeText && !includeImage) return null

        val logoBitmap = if (includeImage) {
            runCatching { BitmapFactory.decodeFile(config.imagePath) }.getOrNull()
        } else {
            null
        }
        if (!includeText && logoBitmap == null) return null

        val baseSize = (videoShortSide * config.size.widthFraction).roundToInt().coerceIn(120, 620)
        val textSizePx = (baseSize * 0.16f).coerceIn(20f, 76f)
        val logoTargetPx = (textSizePx * 1.45f).roundToInt().coerceIn(28, 120)
        val padH = (textSizePx * 0.65f).roundToInt().coerceAtLeast(12)
        val padV = (textSizePx * 0.42f).roundToInt().coerceAtLeast(8)
        val gap = if (logoBitmap != null && includeText) (textSizePx * 0.45f).roundToInt().coerceAtLeast(8) else 0

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = textSizePx
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color.WHITE
            if (config.textStyle == WatermarkTextStyle.MINIMAL_SHADOW) {
                setShadowLayer(6f, 2f, 2f, Color.argb(190, 0, 0, 0))
            }
        }
        val strokePaint = if (config.textStyle == WatermarkTextStyle.BOLD_OUTLINE) {
            Paint(textPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = (textSizePx * 0.14f).coerceAtLeast(3f)
                strokeJoin = Paint.Join.ROUND
                color = Color.argb(230, 12, 16, 26)
            }
        } else {
            null
        }

        val label = if (includeText) config.text.trim() else ""
        val textWidth = if (includeText) textPaint.measureText(label).roundToInt() else 0
        val fm = textPaint.fontMetrics
        val textHeight = if (includeText) (fm.descent - fm.ascent).roundToInt() else 0

        val scaledLogo = logoBitmap?.let { src ->
            val maxSrc = max(src.width, src.height).coerceAtLeast(1)
            val targetMax = if (!includeText) (baseSize * 0.55f).roundToInt().coerceIn(48, 220) else logoTargetPx
            val ratio = targetMax.toFloat() / maxSrc.toFloat()
            val w = (src.width * ratio).roundToInt().coerceAtLeast(1)
            val h = (src.height * ratio).roundToInt().coerceAtLeast(1)
            val s = Bitmap.createScaledBitmap(src, w, h, true)
            if (s !== src) src.recycle()
            s
        }

        val logoW = scaledLogo?.width ?: 0
        val logoH = scaledLogo?.height ?: 0

        val contentW = logoW + gap + textWidth
        val contentH = max(logoH, textHeight).coerceAtLeast(24)

        val totalW = (contentW + padH * 2).coerceAtLeast(32)
        val totalH = (contentH + padV * 2).coerceAtLeast(32)

        val badge = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(badge)

        if (config.textStyle == WatermarkTextStyle.GLASS_PILL) {
            val radius = totalH * 0.36f
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(170, 15, 23, 42)
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(95, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = max(2f, textSizePx * 0.06f)
            }
            val rect = RectF(2f, 2f, totalW - 2f, totalH - 2f)
            canvas.drawRoundRect(rect, radius, radius, bgPaint)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
        }

        var cursorX = padH.toFloat()
        if (scaledLogo != null) {
            val logoTop = (totalH - logoH) / 2f
            canvas.drawBitmap(scaledLogo, cursorX, logoTop, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            cursorX += logoW + gap
            scaledLogo.recycle()
        }

        if (includeText) {
            val baseline = (totalH / 2f) - ((fm.ascent + fm.descent) / 2f)
            if (strokePaint != null) {
                canvas.drawText(label, cursorX, baseline, strokePaint)
            }
            canvas.drawText(label, cursorX, baseline, textPaint)
        }

        return badge
    }
}
