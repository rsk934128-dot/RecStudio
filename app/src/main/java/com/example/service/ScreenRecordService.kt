package com.example.service

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import com.example.MainActivity
import com.example.R
import com.example.data.WatermarkConfig
import com.example.data.WatermarkEngine
import com.example.model.AudioSourceOption
import com.example.model.FacecamShape
import com.example.model.FacecamSize
import com.example.model.MagicBrushStyle
import com.example.model.RecorderSettings
import com.example.model.RecordingEvent
import com.example.model.RecordingOrientation
import com.example.model.RecordingStatus
import com.example.model.ShakeSensitivity
import com.example.model.WatermarkMode
import com.example.model.WatermarkOpacity
import com.example.model.WatermarkPosition
import com.example.model.WatermarkSize
import com.example.model.WatermarkTextStyle
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScreenRecordService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var codecRecorder: MediaCodecAudioVideoRecorder? = null
    private var facecamOverlay: FacecamOverlayController? = null
    private var magicBrushOverlay: MagicBrushOverlayController? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var mediaStoreUri: Uri? = null
    private var legacyOutputFile: File? = null
    private var rawWatermarkSourceFile: File? = null
    private var watermarkConfig: WatermarkConfig = WatermarkConfig()
    private var capturedWidth: Int = 1080
    private var capturedHeight: Int = 1920
    private var shakeToStopEnabled: Boolean = false
    private var shakeSensitivity: ShakeSensitivity = ShakeSensitivity.NORMAL
    private var shakeDetector: ShakeToStopDetector? = null

    private var countdownJob: Job? = null
    private var timerJob: Job? = null

    private var isRecording = false
    private var isPaused = false
    private var isStopping = false
    private var accumulatedElapsedMs = 0L
    private var segmentStartMs = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            if (!isStopping) {
                stopAndSaveRecording()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStartAction(intent)
            ACTION_PAUSE -> handlePauseAction()
            ACTION_RESUME -> handleResumeAction()
            ACTION_STOP -> stopAndSaveRecording()
            ACTION_CANCEL_COUNTDOWN -> cancelCountdownAndStop()
            ACTION_UPDATE_MAGIC_BRUSH -> handleUpdateMagicBrush(intent)
            ACTION_UPDATE_SHAKE_TO_STOP -> handleUpdateShakeToStop(intent)
        }
        return START_NOT_STICKY
    }

    private fun handleUpdateShakeToStop(intent: Intent) {
        shakeToStopEnabled = intent.getBooleanExtra(EXTRA_SHAKE_TO_STOP, false)
        shakeSensitivity = runCatching {
            ShakeSensitivity.valueOf(
                intent.getStringExtra(EXTRA_SHAKE_SENSITIVITY) ?: ShakeSensitivity.NORMAL.name
            )
        }.getOrDefault(ShakeSensitivity.NORMAL)

        if (isRecording && shakeToStopEnabled) {
            val detector = shakeDetector ?: ShakeToStopDetector(this) {
                if (!isStopping) {
                    stopAndSaveRecording()
                }
            }.also { shakeDetector = it }
            detector.start(shakeSensitivity)
            detector.updateSensitivity(shakeSensitivity)
        } else {
            runCatching { shakeDetector?.stop() }
            shakeDetector = null
        }
    }

    private fun handleUpdateMagicBrush(intent: Intent) {
        if (!isRecording && countdownJob?.isActive != true) return
        val enabled = intent.getBooleanExtra(EXTRA_MAGIC_BRUSH_ENABLED, false)
        val style = runCatching {
            MagicBrushStyle.valueOf(intent.getStringExtra(EXTRA_MAGIC_BRUSH_STYLE) ?: MagicBrushStyle.MAGIC_GLOW.name)
        }.getOrDefault(MagicBrushStyle.MAGIC_GLOW)
        val canDrawOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        if (enabled && canDrawOverlay) {
            if (magicBrushOverlay == null) {
                magicBrushOverlay = MagicBrushOverlayController(this).also {
                    it.show(initialStyle = style)
                }
            }
        } else {
            runCatching { magicBrushOverlay?.dismiss() }
            magicBrushOverlay = null
        }
    }

    private fun handleStartAction(intent: Intent) {
        if (isRecording || countdownJob?.isActive == true) return
        isStopping = false

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val dataIntent = IntentCompat.getParcelableExtra(intent, EXTRA_DATA_INTENT, Intent::class.java)
        if (resultCode != Activity.RESULT_OK || dataIntent == null) {
            RecordingStateHolder.emitEvent(RecordingEvent.Error("Invalid screen capture permission"))
            stopSelf()
            return
        }

        val shortSide = intent.getIntExtra(EXTRA_SHORT_SIDE, 1080)
        val fps = intent.getIntExtra(EXTRA_FPS, 30)
        val bitrate = intent.getIntExtra(EXTRA_BITRATE, 8_000_000)
        val audioSourceName = intent.getStringExtra(EXTRA_AUDIO_SOURCE) ?: AudioSourceOption.MUTE.name
        val audioSource = runCatching { AudioSourceOption.valueOf(audioSourceName) }
            .getOrDefault(AudioSourceOption.MUTE)
        val orientationName = intent.getStringExtra(EXTRA_ORIENTATION) ?: RecordingOrientation.AUTO.name
        val orientation = runCatching { RecordingOrientation.valueOf(orientationName) }
            .getOrDefault(RecordingOrientation.AUTO)
        val countdownSec = intent.getIntExtra(EXTRA_COUNTDOWN_SEC, 0)
        val facecamEnabled = intent.getBooleanExtra(EXTRA_FACECAM_ENABLED, false)
        val facecamFront = intent.getBooleanExtra(EXTRA_FACECAM_FRONT, true)
        val facecamShape = runCatching {
            FacecamShape.valueOf(intent.getStringExtra(EXTRA_FACECAM_SHAPE) ?: FacecamShape.CIRCLE.name)
        }.getOrDefault(FacecamShape.CIRCLE)
        val facecamSize = runCatching {
            FacecamSize.valueOf(intent.getStringExtra(EXTRA_FACECAM_SIZE) ?: FacecamSize.MEDIUM.name)
        }.getOrDefault(FacecamSize.MEDIUM)
        val magicBrushEnabled = intent.getBooleanExtra(EXTRA_MAGIC_BRUSH_ENABLED, false)
        val magicBrushStyle = runCatching {
            MagicBrushStyle.valueOf(intent.getStringExtra(EXTRA_MAGIC_BRUSH_STYLE) ?: MagicBrushStyle.MAGIC_GLOW.name)
        }.getOrDefault(MagicBrushStyle.MAGIC_GLOW)
        watermarkConfig = WatermarkConfig(
            enabled = intent.getBooleanExtra(EXTRA_WATERMARK_ENABLED, false),
            mode = runCatching {
                WatermarkMode.valueOf(intent.getStringExtra(EXTRA_WATERMARK_MODE) ?: WatermarkMode.TEXT_ONLY.name)
            }.getOrDefault(WatermarkMode.TEXT_ONLY),
            text = intent.getStringExtra(EXTRA_WATERMARK_TEXT) ?: "RecStudio",
            imagePath = intent.getStringExtra(EXTRA_WATERMARK_IMAGE_PATH) ?: "",
            position = runCatching {
                WatermarkPosition.valueOf(intent.getStringExtra(EXTRA_WATERMARK_POSITION) ?: WatermarkPosition.BOTTOM_RIGHT.name)
            }.getOrDefault(WatermarkPosition.BOTTOM_RIGHT),
            size = runCatching {
                WatermarkSize.valueOf(intent.getStringExtra(EXTRA_WATERMARK_SIZE) ?: WatermarkSize.MEDIUM.name)
            }.getOrDefault(WatermarkSize.MEDIUM),
            opacity = runCatching {
                WatermarkOpacity.valueOf(intent.getStringExtra(EXTRA_WATERMARK_OPACITY) ?: WatermarkOpacity.BALANCED.name)
            }.getOrDefault(WatermarkOpacity.BALANCED),
            textStyle = runCatching {
                WatermarkTextStyle.valueOf(intent.getStringExtra(EXTRA_WATERMARK_TEXT_STYLE) ?: WatermarkTextStyle.GLASS_PILL.name)
            }.getOrDefault(WatermarkTextStyle.GLASS_PILL)
        )
        shakeToStopEnabled = intent.getBooleanExtra(EXTRA_SHAKE_TO_STOP, false)
        shakeSensitivity = runCatching {
            ShakeSensitivity.valueOf(intent.getStringExtra(EXTRA_SHAKE_SENSITIVITY) ?: ShakeSensitivity.NORMAL.name)
        }.getOrDefault(ShakeSensitivity.NORMAL)

        val canDrawOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        val canUseSystemFacecam = facecamEnabled &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
            canDrawOverlay

        // Android 14+ requires starting foreground service with mediaProjection type BEFORE getMediaProjection()
        val initialNotif = buildNotification(
            title = if (countdownSec > 0) getString(R.string.notification_countdown_title)
            else getString(R.string.notification_recording_title),
            text = if (countdownSec > 0) "${countdownSec}s" else "00:00",
            isCountdown = countdownSec > 0,
            paused = false
        )
        startForegroundCompat(initialNotif, includeCamera = canUseSystemFacecam)

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        val projection = try {
            projectionManager.getMediaProjection(resultCode, dataIntent)
        } catch (e: Exception) {
            RecordingStateHolder.emitEvent(RecordingEvent.Error(e.localizedMessage ?: "Failed to obtain MediaProjection"))
            stopForegroundAndSelf()
            return
        }

        if (projection == null) {
            RecordingStateHolder.emitEvent(RecordingEvent.Error("MediaProjection unavailable"))
            stopForegroundAndSelf()
            return
        }

        mediaProjection = projection
        projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

        if (canUseSystemFacecam) {
            facecamOverlay = FacecamOverlayController(this).also {
                it.show(useFrontCamera = facecamFront, shape = facecamShape, sizeOption = facecamSize)
            }
        }
        if (magicBrushEnabled && canDrawOverlay) {
            magicBrushOverlay = MagicBrushOverlayController(this).also {
                it.show(initialStyle = magicBrushStyle)
            }
        }

        if (countdownSec > 0) {
            countdownJob = serviceScope.launch {
                for (remaining in countdownSec downTo 1) {
                    RecordingStateHolder.updateStatus(RecordingStatus.Countdown(remaining))
                    updateNotification(
                        buildNotification(
                            title = getString(R.string.notification_countdown_title),
                            text = "${remaining}s",
                            isCountdown = true,
                            paused = false
                        )
                    )
                    delay(1000L)
                }
                beginCapture(shortSide, fps, bitrate, audioSource, orientation)
            }
        } else {
            beginCapture(shortSide, fps, bitrate, audioSource, orientation)
        }
    }

    private fun beginCapture(
        shortSide: Int,
        fps: Int,
        bitrate: Int,
        requestedAudioSource: AudioSourceOption,
        orientation: RecordingOrientation
    ) {
        val projection = mediaProjection ?: return
        val (captureWidth, captureHeight, densityDpi) = computeCaptureGeometry(shortSide, orientation)
        capturedWidth = captureWidth
        capturedHeight = captureHeight

        val hasAudioPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val effectiveAudioSource = when {
            !hasAudioPermission -> AudioSourceOption.MUTE
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
                (requestedAudioSource == AudioSourceOption.INTERNAL || requestedAudioSource == AudioSourceOption.BOTH) ->
                if (requestedAudioSource == AudioSourceOption.BOTH) AudioSourceOption.MICROPHONE else AudioSourceOption.MUTE
            else -> requestedAudioSource
        }

        try {
            prepareOutputTarget()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                (effectiveAudioSource == AudioSourceOption.INTERNAL || effectiveAudioSource == AudioSourceOption.BOTH)
            ) {
                val pfd = outputPfd ?: throw IllegalStateException("No MediaStore file descriptor available")
                val internalRecorder = MediaCodecAudioVideoRecorder(
                    mediaProjection = projection,
                    width = captureWidth,
                    height = captureHeight,
                    densityDpi = densityDpi,
                    fps = fps,
                    videoBitrate = bitrate,
                    audioSource = effectiveAudioSource,
                    outputFd = pfd.fileDescriptor
                )
                internalRecorder.start()
                codecRecorder = internalRecorder
            } else {
                val enableMic = effectiveAudioSource == AudioSourceOption.MICROPHONE
                val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    MediaRecorder(this)
                } else {
                    @Suppress("DEPRECATION")
                    MediaRecorder()
                }

                if (enableMic) {
                    recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                }
                recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                if (enableMic) {
                    recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    recorder.setAudioEncodingBitRate(128_000)
                    recorder.setAudioSamplingRate(44_100)
                }
                recorder.setVideoSize(captureWidth, captureHeight)
                recorder.setVideoFrameRate(fps)
                recorder.setVideoEncodingBitRate(bitrate)

                val pfd = outputPfd
                val file = legacyOutputFile
                if (pfd != null) {
                    recorder.setOutputFile(pfd.fileDescriptor)
                } else if (file != null) {
                    recorder.setOutputFile(file.absolutePath)
                } else {
                    throw IllegalStateException("No output target available")
                }

                recorder.prepare()
                val surface = recorder.surface

                virtualDisplay = projection.createVirtualDisplay(
                    "RecStudioDisplay",
                    captureWidth,
                    captureHeight,
                    densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    surface,
                    null,
                    Handler(Looper.getMainLooper())
                )

                recorder.start()
                mediaRecorder = recorder
            }

            isRecording = true
            isPaused = false
            accumulatedElapsedMs = 0L
            segmentStartMs = SystemClock.elapsedRealtime()

            RecordingStateHolder.updateStatus(RecordingStatus.Recording(0L, isPaused = false))
            if (shakeToStopEnabled) {
                shakeDetector = ShakeToStopDetector(this) {
                    if (!isStopping) {
                        stopAndSaveRecording()
                    }
                }.also { it.start(shakeSensitivity) }
            }
            updateNotification(
                buildNotification(
                    title = getString(R.string.notification_recording_title),
                    text = "00:00",
                    isCountdown = false,
                    paused = false
                )
            )
            startTimerLoop()
        } catch (e: Exception) {
            cleanupUnsavedOutput()
            releaseRecorderAndDisplay()
            RecordingStateHolder.updateStatus(RecordingStatus.Idle)
            RecordingStateHolder.emitEvent(
                RecordingEvent.Error(e.localizedMessage ?: "Unable to start screen recording")
            )
            stopForegroundAndSelf()
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive && isRecording) {
                val elapsed = currentElapsedMs()
                RecordingStateHolder.updateStatus(RecordingStatus.Recording(elapsed, isPaused))
                updateNotification(
                    buildNotification(
                        title = if (isPaused) getString(R.string.notification_paused_title)
                        else getString(R.string.notification_recording_title),
                        text = formatElapsed(elapsed),
                        isCountdown = false,
                        paused = isPaused
                    )
                )
                delay(500L)
            }
        }
    }

    private fun handlePauseAction() {
        if (!isRecording || isPaused) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && codecRecorder != null) {
                codecRecorder?.pause()
            } else {
                mediaRecorder?.pause()
            }
            accumulatedElapsedMs += (SystemClock.elapsedRealtime() - segmentStartMs).coerceAtLeast(0L)
            isPaused = true
            val elapsed = accumulatedElapsedMs
            RecordingStateHolder.updateStatus(RecordingStatus.Recording(elapsed, isPaused = true))
            updateNotification(
                buildNotification(
                    title = getString(R.string.notification_paused_title),
                    text = formatElapsed(elapsed),
                    isCountdown = false,
                    paused = true
                )
            )
        } catch (e: Exception) {
            RecordingStateHolder.emitEvent(RecordingEvent.Error(e.localizedMessage ?: "Pause failed"))
        }
    }

    private fun handleResumeAction() {
        if (!isRecording || !isPaused) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && codecRecorder != null) {
                codecRecorder?.resume()
            } else {
                mediaRecorder?.resume()
            }
            segmentStartMs = SystemClock.elapsedRealtime()
            isPaused = false
            val elapsed = accumulatedElapsedMs
            RecordingStateHolder.updateStatus(RecordingStatus.Recording(elapsed, isPaused = false))
            updateNotification(
                buildNotification(
                    title = getString(R.string.notification_recording_title),
                    text = formatElapsed(elapsed),
                    isCountdown = false,
                    paused = false
                )
            )
        } catch (e: Exception) {
            RecordingStateHolder.emitEvent(RecordingEvent.Error(e.localizedMessage ?: "Resume failed"))
        }
    }

    private fun cancelCountdownAndStop() {
        isStopping = true
        countdownJob?.cancel()
        countdownJob = null
        releaseRecorderAndDisplay()
        RecordingStateHolder.updateStatus(RecordingStatus.Idle)
        stopForegroundAndSelf()
    }

    private fun stopAndSaveRecording() {
        if (isStopping) return
        isStopping = true
        countdownJob?.cancel()
        timerJob?.cancel()

        val wasRecording = isRecording
        isRecording = false
        isPaused = false

        if (wasRecording) {
            RecordingStateHolder.updateStatus(RecordingStatus.Saving)
        }

        var stopSucceeded = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && codecRecorder != null) {
            stopSucceeded = runCatching { codecRecorder?.stopAndRelease() ?: false }.getOrDefault(false)
            codecRecorder = null
        } else {
            try {
                mediaRecorder?.stop()
                stopSucceeded = true
            } catch (_: Exception) {
                stopSucceeded = false
            }
        }

        releaseRecorderAndDisplay()

        val rawWatermarkFile = rawWatermarkSourceFile
        rawWatermarkSourceFile = null

        if (wasRecording && stopSucceeded && watermarkConfig.isActive && rawWatermarkFile != null && rawWatermarkFile.exists() && rawWatermarkFile.length() > 0L) {
            updateNotification(
                buildNotification(
                    title = getString(R.string.notification_recording_title),
                    text = getString(R.string.notification_watermarking_text),
                    isCountdown = false,
                    paused = false
                )
            )
            val activeWatermark = watermarkConfig
            val widthForWatermark = capturedWidth
            val heightForWatermark = capturedHeight
            serviceScope.launch {
                val brandedFile = File(cacheDir, "recstudio_branded_${System.currentTimeMillis()}.mp4")
                try {
                    val branded = WatermarkEngine(this@ScreenRecordService).burnWatermarkToFile(
                        sourceFile = rawWatermarkFile,
                        destFile = brandedFile,
                        videoWidth = widthForWatermark,
                        videoHeight = heightForWatermark,
                        config = activeWatermark
                    )
                    val publishSource = if (branded && brandedFile.exists() && brandedFile.length() > 0L) {
                        brandedFile
                    } else {
                        rawWatermarkFile
                    }
                    val savedUri = publishFileToGallery(publishSource)
                    if (savedUri != null) {
                        RecordingStateHolder.emitEvent(RecordingEvent.Saved(savedUri))
                    } else {
                        RecordingStateHolder.emitEvent(RecordingEvent.Error("Could not finalize watermarked recording"))
                    }
                } catch (e: Exception) {
                    val fallbackUri = runCatching { publishFileToGallery(rawWatermarkFile) }.getOrNull()
                    if (fallbackUri != null) {
                        RecordingStateHolder.emitEvent(RecordingEvent.Saved(fallbackUri))
                    } else {
                        RecordingStateHolder.emitEvent(
                            RecordingEvent.Error(e.localizedMessage ?: "Watermarking failed")
                        )
                    }
                } finally {
                    runCatching { if (rawWatermarkFile.exists()) rawWatermarkFile.delete() }
                    runCatching { if (brandedFile.exists()) brandedFile.delete() }
                    RecordingStateHolder.updateStatus(RecordingStatus.Idle)
                    stopForegroundAndSelf()
                }
            }
            return
        }

        if (rawWatermarkFile != null) {
            runCatching { if (rawWatermarkFile.exists()) rawWatermarkFile.delete() }
        }

        if (wasRecording && stopSucceeded) {
            val savedUri = finalizeOutputTarget()
            if (savedUri != null) {
                RecordingStateHolder.emitEvent(RecordingEvent.Saved(savedUri))
            } else {
                RecordingStateHolder.emitEvent(RecordingEvent.Error("Could not finalize recording file"))
            }
        } else {
            cleanupUnsavedOutput()
        }

        RecordingStateHolder.updateStatus(RecordingStatus.Idle)
        stopForegroundAndSelf()
    }

    private fun releaseRecorderAndDisplay() {
        runCatching { shakeDetector?.stop() }
        shakeDetector = null

        runCatching { facecamOverlay?.dismiss() }
        facecamOverlay = null

        runCatching { magicBrushOverlay?.dismiss() }
        magicBrushOverlay = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { codecRecorder?.stopAndRelease() }
            codecRecorder = null
        }

        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        } finally {
            virtualDisplay = null
        }

        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        } finally {
            mediaRecorder = null
        }

        try {
            outputPfd?.close()
        } catch (_: Exception) {
        } finally {
            outputPfd = null
        }

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        } finally {
            mediaProjection = null
        }
    }

    private fun prepareOutputTarget() {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "RecStudio_$timestamp.mp4"

        if (watermarkConfig.isActive) {
            val rawFile = File(cacheDir, "recstudio_raw_$timestamp.mp4")
            if (rawFile.exists()) rawFile.delete()
            rawWatermarkSourceFile = rawFile
            outputPfd = ParcelFileDescriptor.open(
                rawFile,
                ParcelFileDescriptor.MODE_CREATE or
                    ParcelFileDescriptor.MODE_READ_WRITE or
                    ParcelFileDescriptor.MODE_TRUNCATE
            )
            return
        }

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
            val resolver = contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Failed to create MediaStore entry")
            mediaStoreUri = uri
            outputPfd = resolver.openFileDescriptor(uri, "rw")
                ?: throw IllegalStateException("Failed to open MediaStore file descriptor")
        } else {
            val moviesDir = getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: filesDir
            val targetDir = File(moviesDir, "RecStudio").apply { mkdirs() }
            legacyOutputFile = File(targetDir, fileName)
        }
    }

    private suspend fun publishFileToGallery(sourceFile: File): Uri? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return@withContext null
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "RecStudio_$timestamp.mp4"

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
            val resolver = contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } ?: throw IllegalStateException("Unable to open gallery stream")
                val publishValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(uri, publishValues, null, null)
                uri
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val moviesDir = getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: filesDir
            val targetDir = File(moviesDir, "RecStudio").apply { mkdirs() }
            val destFile = File(targetDir, fileName)
            sourceFile.copyTo(destFile, overwrite = true)
            FileProvider.getUriForFile(this@ScreenRecordService, "${packageName}.fileprovider", destFile)
        }
    }

    private fun finalizeOutputTarget(): Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val uri = mediaStoreUri ?: return null
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            contentResolver.update(uri, values, null, null)
            mediaStoreUri = null
            return uri
        } else {
            val file = legacyOutputFile ?: return null
            legacyOutputFile = null
            if (!file.exists() || file.length() == 0L) return null
            return FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        }
    }

    private fun cleanupUnsavedOutput() {
        rawWatermarkSourceFile?.let { file ->
            runCatching { if (file.exists()) file.delete() }
        }
        rawWatermarkSourceFile = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mediaStoreUri?.let { uri ->
                runCatching { contentResolver.delete(uri, null, null) }
            }
            mediaStoreUri = null
        } else {
            legacyOutputFile?.let { file ->
                runCatching { if (file.exists()) file.delete() }
            }
            legacyOutputFile = null
        }
    }

    private fun computeCaptureGeometry(
        targetShortSide: Int,
        orientation: RecordingOrientation
    ): Triple<Int, Int, Int> {
        val windowManager = getSystemService(WindowManager::class.java)
        val rawWidth: Int
        val rawHeight: Int
        val densityDpi: Int

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            rawWidth = bounds.width()
            rawHeight = bounds.height()
            densityDpi = resources.configuration.densityDpi
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            rawWidth = metrics.widthPixels
            rawHeight = metrics.heightPixels
            densityDpi = metrics.densityDpi
        }

        val naturalShort = min(rawWidth, rawHeight).coerceAtLeast(360)
        val naturalLong = max(rawWidth, rawHeight).coerceAtLeast(640)

        val chosenShort = min(targetShortSide, naturalShort)
        val scaledLong = ((chosenShort.toDouble() / naturalShort.toDouble()) * naturalLong.toDouble()).roundToInt()

        val alignedShort = alignTo16(chosenShort)
        val alignedLong = alignTo16(scaledLong)

        val isLandscape = when (orientation) {
            RecordingOrientation.LANDSCAPE -> true
            RecordingOrientation.PORTRAIT -> false
            RecordingOrientation.AUTO -> rawWidth > rawHeight
        }

        val width = if (isLandscape) alignedLong else alignedShort
        val height = if (isLandscape) alignedShort else alignedLong
        return Triple(width, height, densityDpi)
    }

    private fun alignTo16(value: Int): Int {
        val rounded = ((value + 8) / 16) * 16
        return rounded.coerceAtLeast(256)
    }

    private fun currentElapsedMs(): Long {
        return if (isPaused) {
            accumulatedElapsedMs
        } else {
            accumulatedElapsedMs + (SystemClock.elapsedRealtime() - segmentStartMs).coerceAtLeast(0L)
        }
    }

    private fun startForegroundCompat(notification: Notification, includeCamera: Boolean) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && includeCamera) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.notification_channel_description)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun updateNotification(notification: Notification) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(
        title: String,
        text: String,
        isCountdown: Boolean,
        paused: Boolean
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_rec)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        if (isCountdown) {
            val cancelIntent = serviceActionPendingIntent(ACTION_CANCEL_COUNTDOWN, 103)
            builder.addAction(0, getString(R.string.notification_action_stop), cancelIntent)
        } else {
            if (paused) {
                builder.addAction(
                    0,
                    getString(R.string.notification_action_resume),
                    serviceActionPendingIntent(ACTION_RESUME, 101)
                )
            } else {
                builder.addAction(
                    0,
                    getString(R.string.notification_action_pause),
                    serviceActionPendingIntent(ACTION_PAUSE, 101)
                )
            }
            builder.addAction(
                0,
                getString(R.string.notification_action_stop),
                serviceActionPendingIntent(ACTION_STOP, 102)
            )
        }

        return builder.build()
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, ScreenRecordService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun formatElapsed(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    override fun onDestroy() {
        countdownJob?.cancel()
        timerJob?.cancel()
        releaseRecorderAndDisplay()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "recstudio_recording_channel"
        private const val NOTIFICATION_ID = 4041

        const val ACTION_START = "com.example.action.START_RECORDING"
        const val ACTION_PAUSE = "com.example.action.PAUSE_RECORDING"
        const val ACTION_RESUME = "com.example.action.RESUME_RECORDING"
        const val ACTION_STOP = "com.example.action.STOP_RECORDING"
        const val ACTION_CANCEL_COUNTDOWN = "com.example.action.CANCEL_COUNTDOWN"
        const val ACTION_UPDATE_MAGIC_BRUSH = "com.example.action.UPDATE_MAGIC_BRUSH"
        const val ACTION_UPDATE_SHAKE_TO_STOP = "com.example.action.UPDATE_SHAKE_TO_STOP"

        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_DATA_INTENT = "extra_data_intent"
        private const val EXTRA_SHORT_SIDE = "extra_short_side"
        private const val EXTRA_FPS = "extra_fps"
        private const val EXTRA_BITRATE = "extra_bitrate"
        private const val EXTRA_AUDIO_SOURCE = "extra_audio_source"
        private const val EXTRA_ORIENTATION = "extra_orientation"
        private const val EXTRA_COUNTDOWN_SEC = "extra_countdown_sec"
        private const val EXTRA_FACECAM_ENABLED = "extra_facecam_enabled"
        private const val EXTRA_FACECAM_FRONT = "extra_facecam_front"
        private const val EXTRA_FACECAM_SHAPE = "extra_facecam_shape"
        private const val EXTRA_FACECAM_SIZE = "extra_facecam_size"
        private const val EXTRA_MAGIC_BRUSH_ENABLED = "extra_magic_brush_enabled"
        private const val EXTRA_MAGIC_BRUSH_STYLE = "extra_magic_brush_style"
        private const val EXTRA_WATERMARK_ENABLED = "extra_watermark_enabled"
        private const val EXTRA_WATERMARK_MODE = "extra_watermark_mode"
        private const val EXTRA_WATERMARK_TEXT = "extra_watermark_text"
        private const val EXTRA_WATERMARK_IMAGE_PATH = "extra_watermark_image_path"
        private const val EXTRA_WATERMARK_POSITION = "extra_watermark_position"
        private const val EXTRA_WATERMARK_SIZE = "extra_watermark_size"
        private const val EXTRA_WATERMARK_OPACITY = "extra_watermark_opacity"
        private const val EXTRA_WATERMARK_TEXT_STYLE = "extra_watermark_text_style"
        private const val EXTRA_SHAKE_TO_STOP = "extra_shake_to_stop"
        private const val EXTRA_SHAKE_SENSITIVITY = "extra_shake_sensitivity"

        fun createStartIntent(
            context: Context,
            resultCode: Int,
            data: Intent,
            settings: RecorderSettings,
            audioSource: AudioSourceOption
        ): Intent {
            return Intent(context, ScreenRecordService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA_INTENT, data)
                putExtra(EXTRA_SHORT_SIDE, settings.resolution.shortSide)
                putExtra(EXTRA_FPS, settings.frameRate.fps)
                putExtra(EXTRA_BITRATE, settings.bitrate.bps)
                putExtra(EXTRA_AUDIO_SOURCE, audioSource.name)
                putExtra(EXTRA_ORIENTATION, settings.orientation.name)
                putExtra(EXTRA_COUNTDOWN_SEC, settings.countdown.seconds)
                putExtra(EXTRA_FACECAM_ENABLED, settings.facecamEnabled)
                putExtra(EXTRA_FACECAM_FRONT, settings.facecamUseFrontCamera)
                putExtra(EXTRA_FACECAM_SHAPE, settings.facecamShape.name)
                putExtra(EXTRA_FACECAM_SIZE, settings.facecamSize.name)
                putExtra(EXTRA_MAGIC_BRUSH_ENABLED, settings.magicBrushEnabled)
                putExtra(EXTRA_MAGIC_BRUSH_STYLE, settings.magicBrushStyle.name)
                putExtra(EXTRA_WATERMARK_ENABLED, settings.watermarkEnabled)
                putExtra(EXTRA_WATERMARK_MODE, settings.watermarkMode.name)
                putExtra(EXTRA_WATERMARK_TEXT, settings.watermarkText)
                putExtra(EXTRA_WATERMARK_IMAGE_PATH, settings.watermarkImagePath)
                putExtra(EXTRA_WATERMARK_POSITION, settings.watermarkPosition.name)
                putExtra(EXTRA_WATERMARK_SIZE, settings.watermarkSize.name)
                putExtra(EXTRA_WATERMARK_OPACITY, settings.watermarkOpacity.name)
                putExtra(EXTRA_WATERMARK_TEXT_STYLE, settings.watermarkTextStyle.name)
                putExtra(EXTRA_SHAKE_TO_STOP, settings.shakeToStopEnabled)
                putExtra(EXTRA_SHAKE_SENSITIVITY, settings.shakeSensitivity.name)
            }
        }

        fun sendMagicBrushUpdate(context: Context, enabled: Boolean, style: MagicBrushStyle) {
            val intent = Intent(context, ScreenRecordService::class.java).apply {
                action = ACTION_UPDATE_MAGIC_BRUSH
                putExtra(EXTRA_MAGIC_BRUSH_ENABLED, enabled)
                putExtra(EXTRA_MAGIC_BRUSH_STYLE, style.name)
            }
            runCatching { context.startService(intent) }
        }

        fun sendShakeToStopUpdate(
            context: Context,
            enabled: Boolean,
            sensitivity: ShakeSensitivity
        ) {
            val intent = Intent(context, ScreenRecordService::class.java).apply {
                action = ACTION_UPDATE_SHAKE_TO_STOP
                putExtra(EXTRA_SHAKE_TO_STOP, enabled)
                putExtra(EXTRA_SHAKE_SENSITIVITY, sensitivity.name)
            }
            runCatching { context.startService(intent) }
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, ScreenRecordService::class.java).apply {
                this.action = action
            }
            context.startService(intent)
        }
    }
}
