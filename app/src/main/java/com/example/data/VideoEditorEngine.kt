package com.example.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val isFullFrame: Boolean
        get() = left <= 0.005f && top <= 0.005f && right >= 0.995f && bottom >= 0.995f
}

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    FREE("Free", null),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_1_1("1:1", 1f),
    RATIO_4_3("4:3", 4f / 3f)
}

class VideoEditorEngine(private val context: Context) {

    @OptIn(UnstableApi::class)
    suspend fun exportTrimAndCrop(
        sourceUri: Uri,
        trimStartMs: Long,
        trimEndMs: Long,
        cropRect: NormalizedCropRect,
        onProgress: (Float) -> Unit
    ): Uri = withContext(Dispatchers.Main.immediate) {
        val tempFile = File(context.cacheDir, "recstudio_edit_${System.currentTimeMillis()}.mp4")
        if (tempFile.exists()) tempFile.delete()

        try {
            val mediaItemBuilder = MediaItem.Builder().setUri(sourceUri)
            if (trimStartMs > 0L || trimEndMs > trimStartMs) {
                val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStartMs.coerceAtLeast(0L))
                if (trimEndMs > trimStartMs) {
                    clipBuilder.setEndPositionMs(trimEndMs)
                }
                mediaItemBuilder.setClippingConfiguration(clipBuilder.build())
            }
            val mediaItem = mediaItemBuilder.build()

            val videoEffects = mutableListOf<Effect>()
            if (!cropRect.isFullFrame) {
                val ndcLeft = (cropRect.left * 2f - 1f).coerceIn(-1f, 0.95f)
                val ndcRight = (cropRect.right * 2f - 1f).coerceIn(ndcLeft + 0.05f, 1f)
                val ndcBottom = (1f - cropRect.bottom * 2f).coerceIn(-1f, 0.95f)
                val ndcTop = (1f - cropRect.top * 2f).coerceIn(ndcBottom + 0.05f, 1f)
                videoEffects.add(Crop(ndcLeft, ndcRight, ndcBottom, ndcTop))
            }

            val editedItem = EditedMediaItem.Builder(mediaItem)
                .apply {
                    if (videoEffects.isNotEmpty()) {
                        setEffects(Effects(emptyList(), videoEffects))
                    }
                }
                .build()

            var transformerRef: Transformer? = null

            val progressJob = launch {
                val holder = ProgressHolder()
                while (isActive) {
                    val t = transformerRef
                    if (t != null) {
                        val state = t.getProgress(holder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                        }
                    }
                    delay(120L)
                }
            }

            try {
                suspendCancellableCoroutine { continuation ->
                    val listener = object : Transformer.Listener {
                        override fun onCompleted(
                            composition: androidx.media3.transformer.Composition,
                            exportResult: ExportResult
                        ) {
                            if (continuation.isActive) {
                                continuation.resume(Unit)
                            }
                        }

                        override fun onError(
                            composition: androidx.media3.transformer.Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(exportException)
                            }
                        }
                    }

                    val transformer = Transformer.Builder(context)
                        .addListener(listener)
                        .build()
                    transformerRef = transformer

                    continuation.invokeOnCancellation {
                        runCatching { transformer.cancel() }
                    }

                    transformer.start(editedItem, tempFile.absolutePath)
                }
            } finally {
                progressJob.cancel()
            }

            onProgress(1f)
            saveExportedFileToLibrary(tempFile)
        } finally {
            if (tempFile.exists()) {
                runCatching { tempFile.delete() }
            }
        }
    }

    private suspend fun saveExportedFileToLibrary(sourceFile: File): Uri = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            throw IllegalStateException("Exported video file is empty")
        }

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "RecStudio_Edit_$timestamp.mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/RecStudio"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Unable to create MediaStore video entry")

            try {
                resolver.openOutputStream(uri)?.use { outStream ->
                    FileInputStream(sourceFile).use { inStream ->
                        inStream.copyTo(outStream)
                    }
                } ?: throw IllegalStateException("Unable to write to MediaStore output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                uri
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
            val targetDir = File(moviesDir, "RecStudio").apply { mkdirs() }
            val destFile = File(targetDir, fileName)
            sourceFile.copyTo(destFile, overwrite = true)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
        }
    }
}
