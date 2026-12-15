package com.example.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.core.content.FileProvider
import com.example.model.RecordedVideo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RecordingRepository(private val context: Context) {

    private val thumbnailCache = object : LruCache<String, Bitmap>(24) {}

    suspend fun loadRecordings(): List<RecordedVideo> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreRecordings()
        } else {
            queryLegacyRecordings()
        }
    }

    private fun queryMediaStoreRecordings(): List<RecordedVideo> {
        val result = mutableListOf<RecordedVideo>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DATE_ADDED
        )
        val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Video.Media.IS_PENDING} = 0"
        val selectionArgs = arrayOf("%RecStudio%")
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val name = cursor.getString(nameCol) ?: "RecStudio_$id.mp4"
                    val duration = cursor.getLong(durCol)
                    val size = cursor.getLong(sizeCol)
                    val width = cursor.getInt(wCol)
                    val height = cursor.getInt(hCol)
                    val dateAdded = cursor.getLong(dateCol)

                    if (size > 0L) {
                        result.add(
                            RecordedVideo(
                                id = id,
                                uri = uri,
                                displayName = name,
                                durationMs = duration,
                                sizeBytes = size,
                                width = width,
                                height = height,
                                dateAddedSec = dateAdded
                            )
                        )
                    }
                }
            }
        }
        return result
    }

    private fun queryLegacyRecordings(): List<RecordedVideo> {
        val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val targetDir = File(moviesDir, "RecStudio")
        if (!targetDir.exists()) return emptyList()

        val files = targetDir.listFiles { file ->
            file.isFile && file.extension.equals("mp4", ignoreCase = true) && file.length() > 0L
        }?.sortedByDescending { it.lastModified() } ?: emptyList()

        return files.mapIndexed { idx, file ->
            val retriever = MediaMetadataRetriever()
            var durationMs = 0L
            var width = 0
            var height = 0
            runCatching {
                retriever.setDataSource(file.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
            }
            runCatching { retriever.release() }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            RecordedVideo(
                id = file.lastModified() + idx,
                uri = uri,
                displayName = file.name,
                durationMs = durationMs,
                sizeBytes = file.length(),
                width = width,
                height = height,
                dateAddedSec = file.lastModified() / 1000L
            )
        }
    }

    suspend fun loadThumbnail(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val key = uri.toString()
        thumbnailCache.get(key)?.let { return@withContext it }

        val bitmap = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(uri, Size(480, 320), null)
            } else {
                extractFrameBitmap(uri)
            }
        }.getOrElse {
            runCatching { extractFrameBitmap(uri) }.getOrNull()
        }

        if (bitmap != null) {
            thumbnailCache.put(key, bitmap)
        }
        bitmap
    }

    suspend fun extractTimelineFrames(
        uri: Uri,
        durationMs: Long,
        frameCount: Int = 8
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (durationMs <= 0L || frameCount <= 0) return@withContext emptyList()
        val frames = mutableListOf<Bitmap>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val stepMs = durationMs / frameCount.coerceAtLeast(1)
            for (i in 0 until frameCount) {
                val timeUs = ((i * stepMs) + stepMs / 2L).coerceIn(0L, durationMs) * 1000L
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(timeUs)
                if (raw != null) {
                    val scaled = Bitmap.createScaledBitmap(
                        raw,
                        120,
                        (120f * raw.height / raw.width.coerceAtLeast(1)).toInt().coerceIn(48, 220),
                        true
                    )
                    if (scaled !== raw) raw.recycle()
                    frames.add(scaled)
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        frames
    }

    private fun extractFrameBitmap(uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(300_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun renameRecording(video: RecordedVideo, rawNewName: String): Boolean =
        withContext(Dispatchers.IO) {
            val sanitized = rawNewName.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            if (sanitized.isEmpty()) return@withContext false
            val finalName = if (sanitized.endsWith(".mp4", ignoreCase = true)) {
                sanitized
            } else {
                "$sanitized.mp4"
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, finalName)
                    }
                    context.contentResolver.update(video.uri, values, null, null) > 0
                }.getOrDefault(false)
            } else {
                val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                    ?: context.filesDir
                val oldFile = File(File(moviesDir, "RecStudio"), video.displayName)
                val newFile = File(File(moviesDir, "RecStudio"), finalName)
                if (oldFile.exists() && !newFile.exists()) {
                    oldFile.renameTo(newFile)
                } else {
                    false
                }
            }
        }

    suspend fun deleteRecording(video: RecordedVideo): Boolean = withContext(Dispatchers.IO) {
        thumbnailCache.remove(video.uri.toString())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                context.contentResolver.delete(video.uri, null, null) > 0
            }.getOrDefault(false)
        } else {
            val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: context.filesDir
            val file = File(File(moviesDir, "RecStudio"), video.displayName)
            file.exists() && file.delete()
        }
    }
}
