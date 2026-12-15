package com.example.model

import android.net.Uri

enum class VideoResolution(val label: String, val shortSide: Int) {
    UHD_4K("4K", 2160),
    FHD_1080("1080p", 1080),
    HD_720("720p", 720),
    SD_480("480p", 480)
}

enum class FrameRate(val fps: Int) {
    FPS_60(60),
    FPS_30(30),
    FPS_24(24)
}

enum class VideoBitrate(val label: String, val bps: Int) {
    ULTRA_24("24 Mbps", 24_000_000),
    STUDIO_16("16 Mbps", 16_000_000),
    HIGH_12("12 Mbps", 12_000_000),
    BALANCED_8("8 Mbps", 8_000_000),
    COMPACT_4("4 Mbps", 4_000_000),
    LITE_2("2 Mbps", 2_000_000)
}

enum class StudioQualityPreset(
    val resolution: VideoResolution,
    val frameRate: FrameRate,
    val bitrate: VideoBitrate
) {
    ULTRA_4K(VideoResolution.UHD_4K, FrameRate.FPS_60, VideoBitrate.ULTRA_24),
    PRO_1080_60(VideoResolution.FHD_1080, FrameRate.FPS_60, VideoBitrate.HIGH_12),
    BALANCED_1080_30(VideoResolution.FHD_1080, FrameRate.FPS_30, VideoBitrate.BALANCED_8),
    COMPACT_720(VideoResolution.HD_720, FrameRate.FPS_30, VideoBitrate.COMPACT_4),
    LITE_480(VideoResolution.SD_480, FrameRate.FPS_24, VideoBitrate.LITE_2)
}

enum class AudioSourceOption {
    MUTE,
    INTERNAL,
    MICROPHONE,
    BOTH
}

enum class RecordingOrientation {
    AUTO,
    PORTRAIT,
    LANDSCAPE
}

enum class CountdownOption(val seconds: Int) {
    OFF(0),
    THREE_SEC(3),
    FIVE_SEC(5)
}

enum class AppThemeMode {
    DARK,
    LIGHT,
    SYSTEM
}

enum class AppLanguage {
    BENGALI,
    ENGLISH
}

enum class FacecamShape {
    CIRCLE,
    ROUNDED_SQUARE
}

enum class FacecamSize(val dp: Int) {
    SMALL(88),
    MEDIUM(116),
    LARGE(148)
}

enum class MagicBrushStyle {
    MAGIC_GLOW,
    HIGHLIGHTER,
    PEN
}

enum class MagicBrushColor(val argb: Long) {
    CRIMSON(0xFFFF3B5C),
    CYAN(0xFF38BDF8),
    AMBER(0xFFFFB020),
    MINT(0xFF10D98A),
    VIOLET(0xFFA855F7),
    WHITE(0xFFFFFFFF)
}

enum class MagicBrushSize(val dp: Float) {
    THIN(5f),
    MEDIUM(10f),
    THICK(18f)
}

enum class WatermarkMode {
    TEXT_ONLY,
    IMAGE_ONLY,
    TEXT_AND_IMAGE
}

enum class WatermarkPosition {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    CENTER
}

enum class WatermarkSize(val widthFraction: Float) {
    SMALL(0.22f),
    MEDIUM(0.32f),
    LARGE(0.44f)
}

enum class WatermarkOpacity(val alpha: Float, val percent: Int) {
    SUBTLE(0.40f, 40),
    BALANCED(0.70f, 70),
    SOLID(0.95f, 95)
}

enum class WatermarkTextStyle {
    GLASS_PILL,
    BOLD_OUTLINE,
    MINIMAL_SHADOW
}

enum class ShakeSensitivity(val gThreshold: Float) {
    GENTLE(2.1f),
    NORMAL(2.7f),
    FIRM(3.4f)
}

data class RecorderSettings(
    val resolution: VideoResolution = VideoResolution.FHD_1080,
    val frameRate: FrameRate = FrameRate.FPS_30,
    val bitrate: VideoBitrate = VideoBitrate.BALANCED_8,
    val audioSource: AudioSourceOption = AudioSourceOption.MUTE,
    val orientation: RecordingOrientation = RecordingOrientation.AUTO,
    val countdown: CountdownOption = CountdownOption.THREE_SEC,
    val minimizeOnStart: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val language: AppLanguage = AppLanguage.BENGALI,
    val facecamEnabled: Boolean = false,
    val facecamUseFrontCamera: Boolean = true,
    val facecamShape: FacecamShape = FacecamShape.CIRCLE,
    val facecamSize: FacecamSize = FacecamSize.MEDIUM,
    val magicBrushEnabled: Boolean = false,
    val magicBrushStyle: MagicBrushStyle = MagicBrushStyle.MAGIC_GLOW,
    val autoCloudSync: Boolean = false,
    val watermarkEnabled: Boolean = false,
    val watermarkMode: WatermarkMode = WatermarkMode.TEXT_ONLY,
    val watermarkText: String = "RecStudio",
    val watermarkImagePath: String = "",
    val watermarkPosition: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val watermarkSize: WatermarkSize = WatermarkSize.MEDIUM,
    val watermarkOpacity: WatermarkOpacity = WatermarkOpacity.BALANCED,
    val watermarkTextStyle: WatermarkTextStyle = WatermarkTextStyle.GLASS_PILL,
    val shakeToStopEnabled: Boolean = false,
    val shakeSensitivity: ShakeSensitivity = ShakeSensitivity.NORMAL
) {
    val activeQualityPreset: StudioQualityPreset?
        get() = StudioQualityPreset.entries.firstOrNull {
            it.resolution == resolution && it.frameRate == frameRate && it.bitrate == bitrate
        }

    val isWatermarkActive: Boolean
        get() {
            if (!watermarkEnabled) return false
            val hasText = watermarkText.isNotBlank()
            val hasImage = watermarkImagePath.isNotBlank()
            return when (watermarkMode) {
                WatermarkMode.TEXT_ONLY -> hasText
                WatermarkMode.IMAGE_ONLY -> hasImage
                WatermarkMode.TEXT_AND_IMAGE -> hasText || hasImage
            }
        }
}

sealed interface RecordingStatus {
    data object Idle : RecordingStatus
    data class Countdown(val remainingSeconds: Int) : RecordingStatus
    data class Recording(val elapsedMs: Long, val isPaused: Boolean) : RecordingStatus
    data object Saving : RecordingStatus
}

sealed interface RecordingEvent {
    data class Saved(val uri: Uri) : RecordingEvent
    data class Error(val message: String) : RecordingEvent
}

data class RecordedVideo(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long
)

enum class GifLoopMode {
    INFINITE,
    ONCE,
    CUSTOM
}

enum class GifResolutionPreset(val maxSidePx: Int, val label: String) {
    COMPACT_360(360, "360p"),
    STANDARD_480(480, "480p"),
    HD_640(640, "640p")
}

data class GifExportConfig(
    val startMs: Long = 0L,
    val endMs: Long = 10_000L,
    val fps: Int = 12,
    val loopMode: GifLoopMode = GifLoopMode.INFINITE,
    val customLoopCount: Int = 3,
    val resolution: GifResolutionPreset = GifResolutionPreset.STANDARD_480
)

data class GifExportResult(
    val uri: Uri,
    val fileName: String,
    val sizeBytes: Long,
    val frameCount: Int,
    val fps: Int,
    val loopMode: GifLoopMode,
    val customLoopCount: Int
)

