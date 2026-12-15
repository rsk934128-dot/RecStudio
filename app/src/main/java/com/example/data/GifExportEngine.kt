package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.GifExportConfig
import com.example.model.GifExportResult
import com.example.model.GifLoopMode
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class GifExportEngine(private val context: Context) {

    suspend fun exportToGif(
        sourceUri: Uri,
        config: GifExportConfig,
        onProgress: (Float) -> Unit
    ): GifExportResult = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "recstudio_gif_${System.currentTimeMillis()}.gif")
        if (tempFile.exists()) tempFile.delete()

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, sourceUri)
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 720
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 1280
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(500L) ?: 1_000L

            val orientedW = if (rotation == 90 || rotation == 270) rawH else rawW
            val orientedH = if (rotation == 90 || rotation == 270) rawW else rawH

            val maxSourceSide = max(orientedW, orientedH).coerceAtLeast(1)
            val targetMaxSide = config.resolution.maxSidePx.coerceAtMost(maxSourceSide)
            val scale = targetMaxSide.toFloat() / maxSourceSide.toFloat()
            val outW = ((orientedW * scale).roundToInt()).coerceAtLeast(64)
            val outH = ((orientedH * scale).roundToInt()).coerceAtLeast(64)

            val startMs = config.startMs.coerceIn(0L, (durationMs - 300L).coerceAtLeast(0L))
            val endMs = config.endMs.coerceIn(startMs + 300L, durationMs)
            val spanMs = (endMs - startMs).coerceAtLeast(300L)

            val fps = config.fps.coerceIn(2, 30)
            val frameStepMs = (1000.0 / fps.toDouble()).coerceAtLeast(33.0)
            val frameCount = ((spanMs.toDouble() / frameStepMs).roundToInt() + 1).coerceIn(2, 450)

            val netscapeRepeat: Int? = when (config.loopMode) {
                GifLoopMode.INFINITE -> 0
                GifLoopMode.ONCE -> null
                GifLoopMode.CUSTOM -> (config.customLoopCount - 1).coerceIn(1, 65535)
            }

            onProgress(0.02f)

            FileOutputStream(tempFile).use { fos ->
                val encoder = GifEncoder(
                    outputStream = fos,
                    width = outW,
                    height = outH,
                    fps = fps,
                    repeatCount = netscapeRepeat
                )

                var encodedFrames = 0
                for (i in 0 until frameCount) {
                    currentCoroutineContext().ensureActive()

                    val targetMs = (startMs + (i * frameStepMs).roundToLong()).coerceIn(startMs, endMs)
                    val timeUs = targetMs * 1000L

                    val frameBitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST,
                            outW,
                            outH
                        ) ?: retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            outW,
                            outH
                        )
                    } else {
                        val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                            ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        if (raw != null) {
                            val scaled = Bitmap.createScaledBitmap(raw, outW, outH, true)
                            if (scaled !== raw) raw.recycle()
                            scaled
                        } else {
                            null
                        }
                    }

                    if (frameBitmap != null) {
                        try {
                            encoder.addFrame(frameBitmap)
                            encodedFrames++
                        } finally {
                            frameBitmap.recycle()
                        }
                    }

                    onProgress(((i + 1).toFloat() / frameCount.toFloat() * 0.94f).coerceIn(0.02f, 0.94f))
                }

                if (encodedFrames == 0) {
                    throw IllegalStateException("Unable to extract video frames for GIF")
                }

                encoder.finish()

                onProgress(0.97f)
                val (savedUri, fileName, finalSize) = saveGifToPictures(tempFile)
                onProgress(1f)

                return@withContext GifExportResult(
                    uri = savedUri,
                    fileName = fileName,
                    sizeBytes = finalSize,
                    frameCount = encodedFrames,
                    fps = fps,
                    loopMode = config.loopMode,
                    customLoopCount = config.customLoopCount
                )
            }
        } finally {
            runCatching { retriever.release() }
            if (tempFile.exists()) {
                runCatching { tempFile.delete() }
            }
        }
    }

    private fun saveGifToPictures(sourceFile: File): Triple<Uri, String, Long> {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            throw IllegalStateException("Generated GIF file is empty")
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "RecStudio_GIF_$timestamp.gif"
        val fileSize = sourceFile.length()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/gif")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/RecStudio"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to create MediaStore GIF entry")

            try {
                resolver.openOutputStream(uri)?.use { outStream ->
                    FileInputStream(sourceFile).use { inStream ->
                        inStream.copyTo(outStream)
                    }
                } ?: throw IllegalStateException("Unable to write GIF to MediaStore")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                Triple(uri, fileName, fileSize)
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val picturesDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
            val targetDir = File(picturesDir, "RecStudio").apply { mkdirs() }
            val destFile = File(targetDir, fileName)
            sourceFile.copyTo(destFile, overwrite = true)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
            Triple(uri, fileName, fileSize)
        }
    }
}
