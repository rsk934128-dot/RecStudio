package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.R
import com.example.model.CloudBackupConstants
import com.example.model.RecordedVideo
import com.example.model.VideoBackupChunk
import com.example.model.VideoBackupRecord
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class ClipTooLargeForCloudException(val sizeBytes: Long) : Exception(
    "Clip exceeds 12 MB cloud backup limit ($sizeBytes bytes)"
)

class CloudBackupRepository(
    private val context: Context,
    private val recordingRepository: RecordingRepository
) {

    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    }

    private fun backupsCollection(uid: String) =
        db.collection("users").document(uid).collection("backups")

    fun computeBackupId(video: RecordedVideo): String =
        computeBackupId(video.displayName, video.sizeBytes, video.dateAddedSec)

    fun computeBackupId(displayName: String, sizeBytes: Long, dateAddedSec: Long): String {
        val raw = "${displayName}_${sizeBytes}_$dateAddedSec"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun observeBackups(uid: String): Flow<List<VideoBackupRecord>> = callbackFlow {
        val path = "users/$uid/backups"
        val registration = backupsCollection(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.logError(
                        exception = error,
                        operationType = OperationType.LIST,
                        path = path,
                        auth = Firebase.auth
                    )
                    return@addSnapshotListener
                }
                val records = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        VideoBackupRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } ?: emptyList()
                trySend(records)
            }

        awaitClose {
            registration.remove()
        }
    }

    suspend fun backupVideo(
        uid: String,
        video: RecordedVideo,
        onProgress: (Float) -> Unit
    ): Result<VideoBackupRecord> = withContext(Dispatchers.IO) {
        val backupId = computeBackupId(video)
        val backupPath = "users/$uid/backups/$backupId"

        try {
            if (video.sizeBytes <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Empty recording"))
            }
            if (video.sizeBytes > CloudBackupConstants.MAX_BACKUP_SIZE_BYTES) {
                return@withContext Result.failure(ClipTooLargeForCloudException(video.sizeBytes))
            }

            val bytes = context.contentResolver.openInputStream(video.uri)?.use { input ->
                input.readBytes()
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read recording file"))

            if (bytes.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Empty recording stream"))
            }
            if (bytes.size.toLong() > CloudBackupConstants.MAX_BACKUP_SIZE_BYTES) {
                return@withContext Result.failure(ClipTooLargeForCloudException(bytes.size.toLong()))
            }

            val chunkSize = CloudBackupConstants.CHUNK_RAW_BYTES
            val chunkCount = ((bytes.size + chunkSize - 1) / chunkSize).coerceIn(1, 32)
            val thumbnailBase64 = encodeThumbnailBase64(video.uri)
            val safeName = video.displayName.take(160).ifBlank { "RecStudio_${video.id}.mp4" }

            onProgress(0.05f)

            val backupRef = backupsCollection(uid).document(backupId)
            val initialPayload = hashMapOf<String, Any>(
                "userId" to uid,
                "displayName" to safeName,
                "durationMs" to video.durationMs.coerceIn(0L, 86_400_000L),
                "sizeBytes" to bytes.size.toLong(),
                "width" to video.width.coerceIn(0, 8192),
                "height" to video.height.coerceIn(0, 8192),
                "dateAddedSec" to video.dateAddedSec.coerceAtLeast(0L),
                "chunkCount" to chunkCount,
                "status" to "uploading",
                "thumbnailBase64" to thumbnailBase64,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            backupRef.set(initialPayload).await()

            for (index in 0 until chunkCount) {
                val start = index * chunkSize
                val end = minOf(bytes.size, start + chunkSize)
                val slice = bytes.copyOfRange(start, end)
                val chunkBase64 = Base64.encodeToString(slice, Base64.NO_WRAP)
                val chunkId = "chunk_${index.toString().padStart(3, '0')}"
                val chunkPath = "$backupPath/chunks/$chunkId"

                val chunkPayload = hashMapOf<String, Any>(
                    "userId" to uid,
                    "chunkIndex" to index,
                    "data" to chunkBase64,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                try {
                    backupRef.collection("chunks").document(chunkId).set(chunkPayload).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    FirestoreErrorHandler.logError(e, OperationType.CREATE, chunkPath, Firebase.auth)
                    return@withContext Result.failure(e)
                }
                onProgress(0.10f + 0.82f * ((index + 1).toFloat() / chunkCount.toFloat()))
            }

            backupRef.update(
                mapOf(
                    "status" to "ready",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val finalSnap = backupRef.get().await()
            val savedRecord = finalSnap.toObject(
                VideoBackupRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: VideoBackupRecord(
                id = backupId,
                userId = uid,
                displayName = safeName,
                durationMs = video.durationMs,
                sizeBytes = bytes.size.toLong(),
                width = video.width,
                height = video.height,
                dateAddedSec = video.dateAddedSec,
                chunkCount = chunkCount,
                status = "ready",
                thumbnailBase64 = thumbnailBase64
            )
            onProgress(1f)
            Result.success(savedRecord)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logError(e, OperationType.WRITE, backupPath, Firebase.auth)
            Result.failure(e)
        }
    }

    suspend fun restoreBackup(
        uid: String,
        backup: VideoBackupRecord,
        onProgress: (Float) -> Unit
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val chunksPath = "users/$uid/backups/${backup.id}/chunks"
        try {
            onProgress(0.08f)
            val chunkSnap = backupsCollection(uid)
                .document(backup.id)
                .collection("chunks")
                .orderBy("chunkIndex", Query.Direction.ASCENDING)
                .get()
                .await()

            val chunks = chunkSnap.documents.mapNotNull { doc ->
                doc.toObject(
                    VideoBackupChunk::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }.sortedBy { it.chunkIndex }

            if (chunks.isEmpty() || chunks.size < backup.chunkCount) {
                return@withContext Result.failure(
                    IllegalStateException("Cloud backup chunks are incomplete")
                )
            }

            val outputStream = ByteArrayOutputStream(backup.sizeBytes.toInt().coerceAtLeast(1024))
            chunks.forEachIndexed { idx, chunk ->
                val decoded = Base64.decode(chunk.data, Base64.DEFAULT)
                outputStream.write(decoded)
                onProgress(0.15f + 0.65f * ((idx + 1).toFloat() / chunks.size.toFloat()))
            }

            val restoredBytes = outputStream.toByteArray()
            val targetName = buildRestoredFileName(backup.displayName)
            val restoredUri = writeRestoredMp4ToGallery(restoredBytes, targetName)
                ?: return@withContext Result.failure(
                    IllegalStateException("Failed to write restored video to storage")
                )

            onProgress(1f)
            Result.success(restoredUri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logError(e, OperationType.LIST, chunksPath, Firebase.auth)
            Result.failure(e)
        }
    }

    suspend fun deleteBackup(uid: String, backupId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val backupPath = "users/$uid/backups/$backupId"
        try {
            val backupRef = backupsCollection(uid).document(backupId)
            val chunkDocs = backupRef.collection("chunks").get().await().documents
            if (chunkDocs.isNotEmpty()) {
                chunkDocs.chunked(400).forEach { batchDocs ->
                    val batch = db.batch()
                    batchDocs.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            backupRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            FirestoreErrorHandler.logError(e, OperationType.DELETE, backupPath, Firebase.auth)
            Result.failure(e)
        }
    }

    private suspend fun encodeThumbnailBase64(uri: Uri): String {
        val rawBitmap = recordingRepository.loadThumbnail(uri) ?: return ""
        return try {
            val targetW = 240
            val targetH = (240f * rawBitmap.height / rawBitmap.width.coerceAtLeast(1))
                .toInt()
                .coerceIn(120, 420)
            val scaled = if (rawBitmap.width > targetW) {
                Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
            } else {
                rawBitmap
            }
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 58, baos)
            if (scaled !== rawBitmap) scaled.recycle()
            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            if (encoded.length <= CloudBackupConstants.MAX_THUMBNAIL_BASE64_CHARS) encoded else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun buildRestoredFileName(originalName: String): String {
        val clean = originalName.trim().ifEmpty { "RecStudio_Restored.mp4" }
        val base = clean.removeSuffix(".mp4").removeSuffix(".MP4")
        return if (clean.endsWith(".mp4", ignoreCase = true)) {
            "${base}_cloud.mp4"
        } else {
            "${base}_cloud.mp4"
        }
    }

    private fun writeRestoredMp4ToGallery(bytes: ByteArray, fileName: String): Uri? {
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
            val itemUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            return try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: throw IllegalStateException("Unable to open output stream")

                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(itemUri, publishValues, null, null)
                itemUri
            } catch (e: Exception) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw e
            }
        } else {
            val moviesDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: context.filesDir
            val targetDir = File(moviesDir, "RecStudio").apply { mkdirs() }
            val outFile = File(targetDir, fileName)
            FileOutputStream(outFile).use { out ->
                out.write(bytes)
                out.flush()
            }
            return FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
        }
    }
}
