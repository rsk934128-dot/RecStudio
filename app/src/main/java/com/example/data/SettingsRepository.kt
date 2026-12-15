package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.AudioSourceOption
import com.example.model.CountdownOption
import com.example.model.FacecamShape
import com.example.model.FacecamSize
import com.example.model.FrameRate
import com.example.model.MagicBrushStyle
import com.example.model.RecorderSettings
import com.example.model.RecordingOrientation
import com.example.model.ShakeSensitivity
import com.example.model.StudioQualityPreset
import com.example.model.VideoBitrate
import com.example.model.VideoResolution
import com.example.model.WatermarkMode
import com.example.model.WatermarkOpacity
import com.example.model.WatermarkPosition
import com.example.model.WatermarkSize
import com.example.model.WatermarkTextStyle
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "recstudio_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val RESOLUTION = stringPreferencesKey("resolution")
        val FRAME_RATE = stringPreferencesKey("frame_rate")
        val BITRATE = stringPreferencesKey("bitrate")
        val AUDIO_SOURCE = stringPreferencesKey("audio_source")
        val ORIENTATION = stringPreferencesKey("orientation")
        val COUNTDOWN = stringPreferencesKey("countdown")
        val MINIMIZE_ON_START = booleanPreferencesKey("minimize_on_start")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val FACECAM_ENABLED = booleanPreferencesKey("facecam_enabled")
        val FACECAM_FRONT = booleanPreferencesKey("facecam_front")
        val FACECAM_SHAPE = stringPreferencesKey("facecam_shape")
        val FACECAM_SIZE = stringPreferencesKey("facecam_size")
        val MAGIC_BRUSH_ENABLED = booleanPreferencesKey("magic_brush_enabled")
        val MAGIC_BRUSH_STYLE = stringPreferencesKey("magic_brush_style")
        val AUTO_CLOUD_SYNC = booleanPreferencesKey("auto_cloud_sync")
        val WATERMARK_ENABLED = booleanPreferencesKey("watermark_enabled")
        val WATERMARK_MODE = stringPreferencesKey("watermark_mode")
        val WATERMARK_TEXT = stringPreferencesKey("watermark_text")
        val WATERMARK_IMAGE_PATH = stringPreferencesKey("watermark_image_path")
        val WATERMARK_POSITION = stringPreferencesKey("watermark_position")
        val WATERMARK_SIZE = stringPreferencesKey("watermark_size")
        val WATERMARK_OPACITY = stringPreferencesKey("watermark_opacity")
        val WATERMARK_TEXT_STYLE = stringPreferencesKey("watermark_text_style")
        val SHAKE_TO_STOP_ENABLED = booleanPreferencesKey("shake_to_stop_enabled")
        val SHAKE_SENSITIVITY = stringPreferencesKey("shake_sensitivity")
    }

    val settingsFlow: Flow<RecorderSettings> = context.settingsDataStore.data.map { prefs ->
        val rawImagePath = prefs[Keys.WATERMARK_IMAGE_PATH] ?: ""
        val validImagePath = if (rawImagePath.isNotBlank() && File(rawImagePath).exists()) rawImagePath else ""
        RecorderSettings(
            resolution = enumOrDefault(prefs[Keys.RESOLUTION], VideoResolution.FHD_1080),
            frameRate = enumOrDefault(prefs[Keys.FRAME_RATE], FrameRate.FPS_30),
            bitrate = enumOrDefault(prefs[Keys.BITRATE], VideoBitrate.BALANCED_8),
            audioSource = enumOrDefault(prefs[Keys.AUDIO_SOURCE], AudioSourceOption.MUTE),
            orientation = enumOrDefault(prefs[Keys.ORIENTATION], RecordingOrientation.AUTO),
            countdown = enumOrDefault(prefs[Keys.COUNTDOWN], CountdownOption.THREE_SEC),
            minimizeOnStart = prefs[Keys.MINIMIZE_ON_START] ?: true,
            themeMode = enumOrDefault(prefs[Keys.THEME_MODE], AppThemeMode.DARK),
            language = enumOrDefault(prefs[Keys.LANGUAGE], AppLanguage.BENGALI),
            facecamEnabled = prefs[Keys.FACECAM_ENABLED] ?: false,
            facecamUseFrontCamera = prefs[Keys.FACECAM_FRONT] ?: true,
            facecamShape = enumOrDefault(prefs[Keys.FACECAM_SHAPE], FacecamShape.CIRCLE),
            facecamSize = enumOrDefault(prefs[Keys.FACECAM_SIZE], FacecamSize.MEDIUM),
            magicBrushEnabled = prefs[Keys.MAGIC_BRUSH_ENABLED] ?: false,
            magicBrushStyle = enumOrDefault(prefs[Keys.MAGIC_BRUSH_STYLE], MagicBrushStyle.MAGIC_GLOW),
            autoCloudSync = prefs[Keys.AUTO_CLOUD_SYNC] ?: false,
            watermarkEnabled = prefs[Keys.WATERMARK_ENABLED] ?: false,
            watermarkMode = enumOrDefault(prefs[Keys.WATERMARK_MODE], WatermarkMode.TEXT_ONLY),
            watermarkText = prefs[Keys.WATERMARK_TEXT] ?: "RecStudio",
            watermarkImagePath = validImagePath,
            watermarkPosition = enumOrDefault(prefs[Keys.WATERMARK_POSITION], WatermarkPosition.BOTTOM_RIGHT),
            watermarkSize = enumOrDefault(prefs[Keys.WATERMARK_SIZE], WatermarkSize.MEDIUM),
            watermarkOpacity = enumOrDefault(prefs[Keys.WATERMARK_OPACITY], WatermarkOpacity.BALANCED),
            watermarkTextStyle = enumOrDefault(prefs[Keys.WATERMARK_TEXT_STYLE], WatermarkTextStyle.GLASS_PILL),
            shakeToStopEnabled = prefs[Keys.SHAKE_TO_STOP_ENABLED] ?: false,
            shakeSensitivity = enumOrDefault(prefs[Keys.SHAKE_SENSITIVITY], ShakeSensitivity.NORMAL)
        )
    }

    suspend fun updateResolution(value: VideoResolution) {
        context.settingsDataStore.edit { it[Keys.RESOLUTION] = value.name }
    }

    suspend fun updateFrameRate(value: FrameRate) {
        context.settingsDataStore.edit { it[Keys.FRAME_RATE] = value.name }
    }

    suspend fun updateBitrate(value: VideoBitrate) {
        context.settingsDataStore.edit { it[Keys.BITRATE] = value.name }
    }

    suspend fun applyQualityPreset(preset: StudioQualityPreset) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.RESOLUTION] = preset.resolution.name
            prefs[Keys.FRAME_RATE] = preset.frameRate.name
            prefs[Keys.BITRATE] = preset.bitrate.name
        }
    }

    suspend fun updateAudioSource(value: AudioSourceOption) {
        context.settingsDataStore.edit { it[Keys.AUDIO_SOURCE] = value.name }
    }

    suspend fun updateOrientation(value: RecordingOrientation) {
        context.settingsDataStore.edit { it[Keys.ORIENTATION] = value.name }
    }

    suspend fun updateCountdown(value: CountdownOption) {
        context.settingsDataStore.edit { it[Keys.COUNTDOWN] = value.name }
    }

    suspend fun updateMinimizeOnStart(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.MINIMIZE_ON_START] = value }
    }

    suspend fun updateThemeMode(value: AppThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = value.name }
    }

    suspend fun updateLanguage(value: AppLanguage) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE] = value.name }
    }

    suspend fun updateFacecamEnabled(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.FACECAM_ENABLED] = value }
    }

    suspend fun updateFacecamFront(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.FACECAM_FRONT] = value }
    }

    suspend fun updateFacecamShape(value: FacecamShape) {
        context.settingsDataStore.edit { it[Keys.FACECAM_SHAPE] = value.name }
    }

    suspend fun updateFacecamSize(value: FacecamSize) {
        context.settingsDataStore.edit { it[Keys.FACECAM_SIZE] = value.name }
    }

    suspend fun updateMagicBrushEnabled(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.MAGIC_BRUSH_ENABLED] = value }
    }

    suspend fun updateMagicBrushStyle(value: MagicBrushStyle) {
        context.settingsDataStore.edit { it[Keys.MAGIC_BRUSH_STYLE] = value.name }
    }

    suspend fun updateAutoCloudSync(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_CLOUD_SYNC] = value }
    }

    suspend fun updateWatermarkEnabled(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.WATERMARK_ENABLED] = value }
    }

    suspend fun updateWatermarkMode(value: WatermarkMode) {
        context.settingsDataStore.edit { it[Keys.WATERMARK_MODE] = value.name }
    }

    suspend fun updateWatermarkText(value: String) {
        context.settingsDataStore.edit { it[Keys.WATERMARK_TEXT] = value.take(36) }
    }

    suspend fun updateWatermarkPosition(value: WatermarkPosition) {
        context.settingsDataStore.edit { it[Keys.WATERMARK_POSITION] = value.name }
    }

    suspend fun updateWatermarkSize(value: WatermarkSize) {
        context.settingsDataStore.edit { it[Keys.WATERMARK_SIZE] = value.name }
    }

    suspend fun updateWatermarkOpacity(value: WatermarkOpacity) {
        context.settingsDataStore.edit { it[Keys.WATERMARK_OPACITY] = value.name }
    }

    suspend fun updateWatermarkTextStyle(value: WatermarkTextStyle) {
        context.settingsDataStore.edit { it[Keys.WATERMARK_TEXT_STYLE] = value.name }
    }

    suspend fun updateShakeToStopEnabled(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHAKE_TO_STOP_ENABLED] = value }
    }

    suspend fun updateShakeSensitivity(value: ShakeSensitivity) {
        context.settingsDataStore.edit { it[Keys.SHAKE_SENSITIVITY] = value.name }
    }

    suspend fun saveWatermarkImageFromUri(sourceUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            val maxDim = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            val sampleSize = (maxDim / 360).coerceAtLeast(1)

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOpts)
            } ?: return@withContext false

            val scale = 360f / max(decoded.width, decoded.height).coerceAtLeast(1)
            val finalBitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).roundToInt().coerceAtLeast(1),
                    (decoded.height * scale).roundToInt().coerceAtLeast(1),
                    true
                )
            } else {
                decoded
            }

            val targetFile = File(context.filesDir, "watermark_logo.png")
            FileOutputStream(targetFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (finalBitmap !== decoded) decoded.recycle()

            context.settingsDataStore.edit { prefs ->
                prefs[Keys.WATERMARK_IMAGE_PATH] = targetFile.absolutePath
                val currentMode = enumOrDefault(prefs[Keys.WATERMARK_MODE], WatermarkMode.TEXT_ONLY)
                if (currentMode == WatermarkMode.TEXT_ONLY) {
                    prefs[Keys.WATERMARK_MODE] = WatermarkMode.TEXT_AND_IMAGE.name
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun clearWatermarkImage() = withContext(Dispatchers.IO) {
        runCatching {
            File(context.filesDir, "watermark_logo.png").delete()
        }
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WATERMARK_IMAGE_PATH] = ""
            val currentMode = enumOrDefault(prefs[Keys.WATERMARK_MODE], WatermarkMode.TEXT_ONLY)
            if (currentMode == WatermarkMode.IMAGE_ONLY) {
                prefs[Keys.WATERMARK_MODE] = WatermarkMode.TEXT_ONLY.name
            }
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
