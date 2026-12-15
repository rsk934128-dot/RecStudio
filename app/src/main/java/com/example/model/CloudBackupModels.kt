package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

object CloudBackupConstants {
    const val MAX_BACKUP_SIZE_BYTES = 12L * 1024L * 1024L // 12 MB
    const val CHUNK_RAW_BYTES = 450 * 1024 // ~600 KB Base64 per chunk document
    const val MAX_THUMBNAIL_BASE64_CHARS = 140_000
}

data class CloudUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val photoUrl: String?
)

@Keep
@IgnoreExtraProperties
data class VideoBackupRecord(
    @DocumentId
    val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val dateAddedSec: Long = 0L,
    val chunkCount: Int = 0,
    val status: String = "ready",
    val thumbnailBase64: String = "",
    @ServerTimestamp
    val createdAt: Timestamp? = null,
    @ServerTimestamp
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoBackupChunk(
    @DocumentId
    val id: String = "",
    val userId: String = "",
    val chunkIndex: Int = 0,
    val data: String = "",
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

sealed interface CloudSyncState {
    data object Idle : CloudSyncState
    data class BackingUp(
        val currentName: String,
        val completedClips: Int,
        val totalClips: Int,
        val progress: Float
    ) : CloudSyncState
    data class Restoring(
        val fileName: String,
        val progress: Float
    ) : CloudSyncState
    data class Deleting(val backupId: String) : CloudSyncState
}
