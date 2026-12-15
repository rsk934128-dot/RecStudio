package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudAuthManager
import com.example.data.CloudAuthResult
import com.example.data.CloudBackupRepository
import com.example.data.GifExportEngine
import com.example.data.NormalizedCropRect
import com.example.data.RecordingRepository
import com.example.data.SettingsRepository
import com.example.data.VideoEditorEngine
import com.example.model.AppLanguage
import com.example.model.AppThemeMode
import com.example.model.AudioSourceOption
import com.example.model.CloudBackupConstants
import com.example.model.CloudSyncState
import com.example.model.CloudUser
import com.example.model.CountdownOption
import com.example.model.FacecamShape
import com.example.model.FacecamSize
import com.example.model.FrameRate
import com.example.model.GifExportConfig
import com.example.model.GifExportResult
import com.example.model.MagicBrushStyle
import com.example.model.RecordedVideo
import com.example.model.RecorderSettings
import com.example.model.RecordingEvent
import com.example.model.RecordingOrientation
import com.example.model.RecordingStatus
import com.example.model.ShakeSensitivity
import com.example.model.StudioQualityPreset
import com.example.model.VideoBackupRecord
import com.example.model.VideoBitrate
import com.example.model.VideoResolution
import com.example.model.WatermarkMode
import com.example.model.WatermarkOpacity
import com.example.model.WatermarkPosition
import com.example.model.WatermarkSize
import com.example.model.WatermarkTextStyle
import com.example.service.RecordingStateHolder
import com.example.service.ScreenRecordService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiToastMessage {
    data object Saved : UiToastMessage
    data object EditedSaved : UiToastMessage
    data object GifSaved : UiToastMessage
    data object Deleted : UiToastMessage
    data object Renamed : UiToastMessage
    data object MicDenied : UiToastMessage
    data object CameraDenied : UiToastMessage
    data object ProjectionDenied : UiToastMessage
    data object CloudSignedIn : UiToastMessage
    data object CloudSignedOut : UiToastMessage
    data class CloudBackupDone(val count: Int) : UiToastMessage
    data class CloudBackupSkippedLarge(val count: Int) : UiToastMessage
    data object CloudRestored : UiToastMessage
    data object CloudBackupDeleted : UiToastMessage
    data object WatermarkImageSaved : UiToastMessage
    data object WatermarkImageError : UiToastMessage
    data class Error(val detail: String) : UiToastMessage
}

sealed interface VideoExportState {
    data object Idle : VideoExportState
    data class Exporting(val progress: Float) : VideoExportState
}

sealed interface GifExportState {
    data object Idle : GifExportState
    data class Exporting(val progress: Float) : GifExportState
    data class Completed(val result: GifExportResult) : GifExportState
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application)
    private val recordingRepository = RecordingRepository(application)
    private val videoEditorEngine = VideoEditorEngine(application)
    private val gifExportEngine = GifExportEngine(application)
    private val cloudAuthManager = CloudAuthManager(application)
    private val cloudBackupRepository = CloudBackupRepository(application, recordingRepository)

    private var activeExportJob: Job? = null
    private var activeGifJob: Job? = null
    private var backupsListenerJob: Job? = null
    private var activeCloudSyncJob: Job? = null

    val settings: StateFlow<RecorderSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = RecorderSettings()
        )

    val recordingStatus: StateFlow<RecordingStatus> = RecordingStateHolder.status

    val cloudUser: StateFlow<CloudUser?> = cloudAuthManager.authStateFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = cloudAuthManager.currentUser
        )

    private val _cloudBackups = MutableStateFlow<List<VideoBackupRecord>>(emptyList())
    val cloudBackups: StateFlow<List<VideoBackupRecord>> = _cloudBackups.asStateFlow()

    private val _cloudSyncState = MutableStateFlow<CloudSyncState>(CloudSyncState.Idle)
    val cloudSyncState: StateFlow<CloudSyncState> = _cloudSyncState.asStateFlow()

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    private val _recordings = MutableStateFlow<List<RecordedVideo>>(emptyList())
    val recordings: StateFlow<List<RecordedVideo>> = _recordings.asStateFlow()

    private val _isLoadingRecordings = MutableStateFlow(false)
    val isLoadingRecordings: StateFlow<Boolean> = _isLoadingRecordings.asStateFlow()

    private val _exportState = MutableStateFlow<VideoExportState>(VideoExportState.Idle)
    val exportState: StateFlow<VideoExportState> = _exportState.asStateFlow()

    private val _gifExportState = MutableStateFlow<GifExportState>(GifExportState.Idle)
    val gifExportState: StateFlow<GifExportState> = _gifExportState.asStateFlow()

    private val _uiMessages = MutableSharedFlow<UiToastMessage>(extraBufferCapacity = 8)
    val uiMessages: SharedFlow<UiToastMessage> = _uiMessages.asSharedFlow()

    init {
        refreshRecordings()
        viewModelScope.launch {
            cloudUser
                .map { it?.uid }
                .distinctUntilChanged()
                .collect { uid ->
                    backupsListenerJob?.cancel()
                    backupsListenerJob = null
                    _cloudBackups.value = emptyList()
                    if (uid != null) {
                        backupsListenerJob = viewModelScope.launch {
                            cloudBackupRepository.observeBackups(uid).collect { records ->
                                _cloudBackups.value = records
                            }
                        }
                    }
                }
        }
        viewModelScope.launch {
            RecordingStateHolder.events.collect { event ->
                when (event) {
                    is RecordingEvent.Saved -> {
                        val updated = recordingRepository.loadRecordings()
                        _recordings.value = updated
                        _uiMessages.tryEmit(UiToastMessage.Saved)
                        val activeUid = cloudUser.value?.uid
                        if (activeUid != null && settings.value.autoCloudSync) {
                            val newClip = updated.firstOrNull { it.uri == event.uri } ?: updated.firstOrNull()
                            if (newClip != null && newClip.sizeBytes in 1..CloudBackupConstants.MAX_BACKUP_SIZE_BYTES) {
                                launchBackupBatch(activeUid, listOf(newClip))
                            } else if (newClip != null && newClip.sizeBytes > CloudBackupConstants.MAX_BACKUP_SIZE_BYTES) {
                                _uiMessages.tryEmit(UiToastMessage.CloudBackupSkippedLarge(1))
                            }
                        }
                    }
                    is RecordingEvent.Error -> {
                        _uiMessages.tryEmit(UiToastMessage.Error(event.message))
                    }
                }
            }
        }
    }

    fun refreshRecordings() {
        viewModelScope.launch {
            _isLoadingRecordings.value = true
            _recordings.value = recordingRepository.loadRecordings()
            _isLoadingRecordings.value = false
        }
    }

    suspend fun loadThumbnail(uri: Uri): Bitmap? = recordingRepository.loadThumbnail(uri)

    suspend fun loadTimelineFrames(uri: Uri, durationMs: Long): List<Bitmap> =
        recordingRepository.extractTimelineFrames(uri, durationMs)

    fun exportEditedVideo(
        source: RecordedVideo,
        trimStartMs: Long,
        trimEndMs: Long,
        cropRect: NormalizedCropRect,
        onCompleted: (RecordedVideo?) -> Unit
    ) {
        if (_exportState.value is VideoExportState.Exporting) return
        activeExportJob = viewModelScope.launch {
            _exportState.value = VideoExportState.Exporting(0f)
            try {
                val exportedUri = videoEditorEngine.exportTrimAndCrop(
                    sourceUri = source.uri,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    cropRect = cropRect,
                    onProgress = { progress ->
                        _exportState.value = VideoExportState.Exporting(progress)
                    }
                )
                val updatedList = recordingRepository.loadRecordings()
                _recordings.value = updatedList
                val exportedItem = updatedList.firstOrNull { it.uri == exportedUri }
                    ?: updatedList.firstOrNull()
                _uiMessages.tryEmit(UiToastMessage.EditedSaved)
                onCompleted(exportedItem)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiMessages.tryEmit(
                    UiToastMessage.Error(e.localizedMessage ?: "Video export failed")
                )
            } finally {
                _exportState.value = VideoExportState.Idle
                activeExportJob = null
            }
        }
    }

    fun cancelVideoExport() {
        activeExportJob?.cancel()
        activeExportJob = null
        _exportState.value = VideoExportState.Idle
    }

    fun exportVideoToGif(source: RecordedVideo, config: GifExportConfig) {
        if (_gifExportState.value is GifExportState.Exporting) return
        activeGifJob = viewModelScope.launch {
            _gifExportState.value = GifExportState.Exporting(0f)
            try {
                val result = gifExportEngine.exportToGif(
                    sourceUri = source.uri,
                    config = config,
                    onProgress = { progress ->
                        _gifExportState.value = GifExportState.Exporting(progress)
                    }
                )
                _gifExportState.value = GifExportState.Completed(result)
                _uiMessages.tryEmit(UiToastMessage.GifSaved)
            } catch (e: kotlinx.coroutines.CancellationException) {
                _gifExportState.value = GifExportState.Idle
                throw e
            } catch (e: Exception) {
                _gifExportState.value = GifExportState.Idle
                _uiMessages.tryEmit(
                    UiToastMessage.Error(e.localizedMessage ?: "GIF export failed")
                )
            } finally {
                activeGifJob = null
            }
        }
    }

    fun cancelGifExport() {
        activeGifJob?.cancel()
        activeGifJob = null
        _gifExportState.value = GifExportState.Idle
    }

    fun resetGifExportState() {
        if (_gifExportState.value !is GifExportState.Exporting) {
            _gifExportState.value = GifExportState.Idle
        }
    }

    fun startRecordingService(resultCode: Int, data: Intent, audioSource: AudioSourceOption) {
        val app = getApplication<Application>()
        val serviceIntent = ScreenRecordService.createStartIntent(
            context = app,
            resultCode = resultCode,
            data = data,
            settings = settings.value,
            audioSource = audioSource
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            app.startForegroundService(serviceIntent)
        } else {
            app.startService(serviceIntent)
        }
    }

    fun pauseRecording() {
        ScreenRecordService.sendAction(getApplication(), ScreenRecordService.ACTION_PAUSE)
    }

    fun resumeRecording() {
        ScreenRecordService.sendAction(getApplication(), ScreenRecordService.ACTION_RESUME)
    }

    fun stopRecording() {
        ScreenRecordService.sendAction(getApplication(), ScreenRecordService.ACTION_STOP)
    }

    fun cancelCountdown() {
        ScreenRecordService.sendAction(getApplication(), ScreenRecordService.ACTION_CANCEL_COUNTDOWN)
    }

    fun notifyMicDeniedFallback() {
        _uiMessages.tryEmit(UiToastMessage.MicDenied)
    }

    fun notifyCameraDenied() {
        _uiMessages.tryEmit(UiToastMessage.CameraDenied)
    }

    fun notifyProjectionDenied() {
        _uiMessages.tryEmit(UiToastMessage.ProjectionDenied)
    }

    fun renameVideo(video: RecordedVideo, newName: String) {
        viewModelScope.launch {
            val ok = recordingRepository.renameRecording(video, newName)
            if (ok) {
                refreshRecordings()
                _uiMessages.tryEmit(UiToastMessage.Renamed)
            }
        }
    }

    fun deleteVideo(video: RecordedVideo) {
        viewModelScope.launch {
            val ok = recordingRepository.deleteRecording(video)
            if (ok) {
                refreshRecordings()
                _uiMessages.tryEmit(UiToastMessage.Deleted)
            }
        }
    }

    fun setResolution(value: VideoResolution) {
        viewModelScope.launch { settingsRepository.updateResolution(value) }
    }

    fun setFrameRate(value: FrameRate) {
        viewModelScope.launch { settingsRepository.updateFrameRate(value) }
    }

    fun setBitrate(value: VideoBitrate) {
        viewModelScope.launch { settingsRepository.updateBitrate(value) }
    }

    fun applyQualityPreset(preset: StudioQualityPreset) {
        viewModelScope.launch { settingsRepository.applyQualityPreset(preset) }
    }

    fun setAudioSource(value: AudioSourceOption) {
        viewModelScope.launch { settingsRepository.updateAudioSource(value) }
    }

    fun setOrientation(value: RecordingOrientation) {
        viewModelScope.launch { settingsRepository.updateOrientation(value) }
    }

    fun setCountdown(value: CountdownOption) {
        viewModelScope.launch { settingsRepository.updateCountdown(value) }
    }

    fun setMinimizeOnStart(value: Boolean) {
        viewModelScope.launch { settingsRepository.updateMinimizeOnStart(value) }
    }

    fun setThemeMode(value: AppThemeMode) {
        viewModelScope.launch { settingsRepository.updateThemeMode(value) }
    }

    fun setLanguage(value: AppLanguage) {
        viewModelScope.launch { settingsRepository.updateLanguage(value) }
    }

    fun setFacecamEnabled(value: Boolean) {
        viewModelScope.launch { settingsRepository.updateFacecamEnabled(value) }
    }

    fun setFacecamUseFrontCamera(value: Boolean) {
        viewModelScope.launch { settingsRepository.updateFacecamFront(value) }
    }

    fun toggleFacecamCamera() {
        setFacecamUseFrontCamera(!settings.value.facecamUseFrontCamera)
    }

    fun setFacecamShape(value: FacecamShape) {
        viewModelScope.launch { settingsRepository.updateFacecamShape(value) }
    }

    fun setFacecamSize(value: FacecamSize) {
        viewModelScope.launch { settingsRepository.updateFacecamSize(value) }
    }

    fun setMagicBrushEnabled(value: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateMagicBrushEnabled(value)
            if (recordingStatus.value !is RecordingStatus.Idle) {
                ScreenRecordService.sendMagicBrushUpdate(
                    context = getApplication(),
                    enabled = value,
                    style = settings.value.magicBrushStyle
                )
            }
        }
    }

    fun setMagicBrushStyle(value: MagicBrushStyle) {
        viewModelScope.launch { settingsRepository.updateMagicBrushStyle(value) }
    }

    fun setAutoCloudSync(value: Boolean) {
        viewModelScope.launch { settingsRepository.updateAutoCloudSync(value) }
    }

    fun setWatermarkEnabled(value: Boolean) {
        viewModelScope.launch { settingsRepository.updateWatermarkEnabled(value) }
    }

    fun setWatermarkMode(value: WatermarkMode) {
        viewModelScope.launch { settingsRepository.updateWatermarkMode(value) }
    }

    fun setWatermarkText(value: String) {
        viewModelScope.launch { settingsRepository.updateWatermarkText(value) }
    }

    fun setWatermarkPosition(value: WatermarkPosition) {
        viewModelScope.launch { settingsRepository.updateWatermarkPosition(value) }
    }

    fun setWatermarkSize(value: WatermarkSize) {
        viewModelScope.launch { settingsRepository.updateWatermarkSize(value) }
    }

    fun setWatermarkOpacity(value: WatermarkOpacity) {
        viewModelScope.launch { settingsRepository.updateWatermarkOpacity(value) }
    }

    fun setWatermarkTextStyle(value: WatermarkTextStyle) {
        viewModelScope.launch { settingsRepository.updateWatermarkTextStyle(value) }
    }

    fun saveWatermarkImage(uri: Uri) {
        viewModelScope.launch {
            val saved = settingsRepository.saveWatermarkImageFromUri(uri)
            if (saved) {
                _uiMessages.tryEmit(UiToastMessage.WatermarkImageSaved)
            } else {
                _uiMessages.tryEmit(UiToastMessage.WatermarkImageError)
            }
        }
    }

    fun clearWatermarkImage() {
        viewModelScope.launch { settingsRepository.clearWatermarkImage() }
    }

    fun setShakeToStopEnabled(value: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateShakeToStopEnabled(value)
            if (recordingStatus.value !is RecordingStatus.Idle) {
                ScreenRecordService.sendShakeToStopUpdate(
                    context = getApplication(),
                    enabled = value,
                    sensitivity = settings.value.shakeSensitivity
                )
            }
        }
    }

    fun setShakeSensitivity(value: ShakeSensitivity) {
        viewModelScope.launch {
            settingsRepository.updateShakeSensitivity(value)
            if (recordingStatus.value !is RecordingStatus.Idle) {
                ScreenRecordService.sendShakeToStopUpdate(
                    context = getApplication(),
                    enabled = settings.value.shakeToStopEnabled,
                    sensitivity = value
                )
            }
        }
    }

    fun trySilentCloudSignIn(uiContext: Context) {
        viewModelScope.launch {
            cloudAuthManager.trySilentSignIn(uiContext)
        }
    }

    fun signInWithGoogle(uiContext: Context) {
        if (_isSigningIn.value) return
        viewModelScope.launch {
            _isSigningIn.value = true
            try {
                when (val result = cloudAuthManager.signInInteractive(uiContext)) {
                    is CloudAuthResult.Success -> _uiMessages.tryEmit(UiToastMessage.CloudSignedIn)
                    CloudAuthResult.Cancelled -> Unit
                    is CloudAuthResult.Failure -> _uiMessages.tryEmit(UiToastMessage.Error(result.message))
                }
            } finally {
                _isSigningIn.value = false
            }
        }
    }

    fun signOutFromCloud() {
        viewModelScope.launch {
            activeCloudSyncJob?.cancel()
            activeCloudSyncJob = null
            backupsListenerJob?.cancel()
            backupsListenerJob = null
            _cloudBackups.value = emptyList()
            _cloudSyncState.value = CloudSyncState.Idle
            cloudAuthManager.signOut()
            _uiMessages.tryEmit(UiToastMessage.CloudSignedOut)
        }
    }

    fun computeBackupId(video: RecordedVideo): String = cloudBackupRepository.computeBackupId(video)

    fun syncAllEligibleRecordings() {
        val uid = cloudUser.value?.uid ?: return
        if (_cloudSyncState.value !is CloudSyncState.Idle) return

        val readyIds = _cloudBackups.value
            .filter { it.status == "ready" }
            .map { it.id }
            .toSet()

        val allClips = _recordings.value
        val pending = allClips.filter { cloudBackupRepository.computeBackupId(it) !in readyIds }
        val eligible = pending.filter { it.sizeBytes in 1L..CloudBackupConstants.MAX_BACKUP_SIZE_BYTES }
        val oversizedCount = pending.count { it.sizeBytes > CloudBackupConstants.MAX_BACKUP_SIZE_BYTES }

        if (eligible.isEmpty()) {
            if (oversizedCount > 0) {
                _uiMessages.tryEmit(UiToastMessage.CloudBackupSkippedLarge(oversizedCount))
            }
            return
        }

        launchBackupBatch(uid, eligible, oversizedCount)
    }

    private fun launchBackupBatch(uid: String, clips: List<RecordedVideo>, oversizedCount: Int = 0) {
        if (_cloudSyncState.value !is CloudSyncState.Idle) return
        activeCloudSyncJob = viewModelScope.launch {
            var uploadedCount = 0
            try {
                clips.forEachIndexed { index, clip ->
                    _cloudSyncState.value = CloudSyncState.BackingUp(
                        currentName = clip.displayName,
                        completedClips = index,
                        totalClips = clips.size,
                        progress = 0f
                    )
                    val res = cloudBackupRepository.backupVideo(uid, clip) { progress ->
                        _cloudSyncState.value = CloudSyncState.BackingUp(
                            currentName = clip.displayName,
                            completedClips = index,
                            totalClips = clips.size,
                            progress = progress
                        )
                    }
                    if (res.isSuccess) {
                        uploadedCount++
                    } else {
                        val err = res.exceptionOrNull()?.localizedMessage ?: "Cloud backup failed"
                        _uiMessages.tryEmit(UiToastMessage.Error(err))
                    }
                }
                if (uploadedCount > 0) {
                    _uiMessages.tryEmit(UiToastMessage.CloudBackupDone(uploadedCount))
                }
                if (oversizedCount > 0) {
                    _uiMessages.tryEmit(UiToastMessage.CloudBackupSkippedLarge(oversizedCount))
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _cloudSyncState.value = CloudSyncState.Idle
                activeCloudSyncJob = null
            }
        }
    }

    fun restoreCloudBackup(backup: VideoBackupRecord) {
        val uid = cloudUser.value?.uid ?: return
        if (_cloudSyncState.value !is CloudSyncState.Idle) return

        activeCloudSyncJob = viewModelScope.launch {
            try {
                _cloudSyncState.value = CloudSyncState.Restoring(backup.displayName, 0.05f)
                val res = cloudBackupRepository.restoreBackup(uid, backup) { progress ->
                    _cloudSyncState.value = CloudSyncState.Restoring(backup.displayName, progress)
                }
                if (res.isSuccess) {
                    refreshRecordings()
                    _uiMessages.tryEmit(UiToastMessage.CloudRestored)
                } else {
                    val err = res.exceptionOrNull()?.localizedMessage ?: "Restore failed"
                    _uiMessages.tryEmit(UiToastMessage.Error(err))
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _cloudSyncState.value = CloudSyncState.Idle
                activeCloudSyncJob = null
            }
        }
    }

    fun deleteCloudBackup(backup: VideoBackupRecord) {
        val uid = cloudUser.value?.uid ?: return
        if (_cloudSyncState.value !is CloudSyncState.Idle) return

        activeCloudSyncJob = viewModelScope.launch {
            try {
                _cloudSyncState.value = CloudSyncState.Deleting(backup.id)
                val res = cloudBackupRepository.deleteBackup(uid, backup.id)
                if (res.isSuccess) {
                    _uiMessages.tryEmit(UiToastMessage.CloudBackupDeleted)
                } else {
                    val err = res.exceptionOrNull()?.localizedMessage ?: "Delete backup failed"
                    _uiMessages.tryEmit(UiToastMessage.Error(err))
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _cloudSyncState.value = CloudSyncState.Idle
                activeCloudSyncJob = null
            }
        }
    }

    fun toggleLanguage() {
        val next = if (settings.value.language == AppLanguage.BENGALI) {
            AppLanguage.ENGLISH
        } else {
            AppLanguage.BENGALI
        }
        setLanguage(next)
    }
}
