package com.example.service

import android.annotation.SuppressLint
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.annotation.RequiresApi
import com.example.model.AudioSourceOption
import java.io.FileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max

@RequiresApi(Build.VERSION_CODES.Q)
class MediaCodecAudioVideoRecorder(
    private val mediaProjection: MediaProjection,
    private val width: Int,
    private val height: Int,
    private val densityDpi: Int,
    private val fps: Int,
    private val videoBitrate: Int,
    private val audioSource: AudioSourceOption,
    private val outputFd: FileDescriptor
) {
    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var internalAudioRecord: AudioRecord? = null
    private var micAudioRecord: AudioRecord? = null
    private var muxer: MediaMuxer? = null

    private val muxerLock = Object()
    @Volatile private var videoTrackIndex = -1
    @Volatile private var audioTrackIndex = -1
    @Volatile private var muxerStarted = false

    @Volatile private var isRunning = false
    @Volatile private var isPaused = false
    @Volatile private var pauseStartNs = 0L
    @Volatile private var totalPausedNs = 0L

    private var videoDrainThread: Thread? = null
    private var audioFeedThread: Thread? = null
    private var audioDrainThread: Thread? = null

    private var lastVideoPtsUs = -1L

    @SuppressLint("MissingPermission")
    fun start() {
        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, videoBitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val vEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        vEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = vEncoder.createInputSurface()
        vEncoder.start()
        videoEncoder = vEncoder
        inputSurface = surface

        val sampleRate = 44_100
        val channelMask = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBufSize = AudioRecord.getMinBufferSize(sampleRate, channelMask, encoding)
            .coerceAtLeast(4096)

        val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, minBufSize * 2)
        }

        val aEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        aEncoder.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        aEncoder.start()
        audioEncoder = aEncoder

        val playbackConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()

        val pcmFormat = AudioFormat.Builder()
            .setEncoding(encoding)
            .setSampleRate(sampleRate)
            .setChannelMask(channelMask)
            .build()

        val intRecord = AudioRecord.Builder()
            .setAudioFormat(pcmFormat)
            .setBufferSizeInBytes(minBufSize * 2)
            .setAudioPlaybackCaptureConfig(playbackConfig)
            .build()
        internalAudioRecord = intRecord

        if (audioSource == AudioSourceOption.BOTH) {
            val mRecord = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(pcmFormat)
                .setBufferSizeInBytes(minBufSize * 2)
                .build()
            micAudioRecord = mRecord
        }

        muxer = MediaMuxer(outputFd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        virtualDisplay = mediaProjection.createVirtualDisplay(
            "RecStudioDisplay",
            width,
            height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            surface,
            null,
            Handler(Looper.getMainLooper())
        )

        isRunning = true
        isPaused = false
        totalPausedNs = 0L

        intRecord.startRecording()
        micAudioRecord?.startRecording()

        videoDrainThread = Thread({ drainVideoLoop() }, "RecStudio-VideoDrain").apply { start() }
        audioFeedThread = Thread({ feedAudioLoop(minBufSize) }, "RecStudio-AudioFeed").apply { start() }
        audioDrainThread = Thread({ drainAudioLoop() }, "RecStudio-AudioDrain").apply { start() }
    }

    fun pause() {
        if (!isRunning || isPaused) return
        pauseStartNs = System.nanoTime()
        isPaused = true
        runCatching { virtualDisplay?.setSurface(null) }
    }

    fun resume() {
        if (!isRunning || !isPaused) return
        totalPausedNs += (System.nanoTime() - pauseStartNs).coerceAtLeast(0L)
        isPaused = false
        runCatching { virtualDisplay?.setSurface(inputSurface) }
    }

    fun stopAndRelease(): Boolean {
        isRunning = false
        synchronized(muxerLock) {
            muxerLock.notifyAll()
        }

        runCatching { videoEncoder?.signalEndOfInputStream() }
        runCatching { audioFeedThread?.join(1500L) }
        runCatching { videoDrainThread?.join(2000L) }
        runCatching { audioDrainThread?.join(2000L) }

        val hadMuxerStarted = muxerStarted

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        runCatching {
            internalAudioRecord?.stop()
            internalAudioRecord?.release()
        }
        internalAudioRecord = null

        runCatching {
            micAudioRecord?.stop()
            micAudioRecord?.release()
        }
        micAudioRecord = null

        runCatching {
            videoEncoder?.stop()
            videoEncoder?.release()
        }
        videoEncoder = null

        runCatching {
            audioEncoder?.stop()
            audioEncoder?.release()
        }
        audioEncoder = null

        runCatching { inputSurface?.release() }
        inputSurface = null

        var stopOk = false
        runCatching {
            if (hadMuxerStarted) {
                muxer?.stop()
                stopOk = true
            }
        }
        runCatching { muxer?.release() }
        muxer = null

        return stopOk
    }

    private fun drainVideoLoop() {
        val encoder = videoEncoder ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        while (true) {
            val index = try {
                encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
            } catch (_: Exception) {
                break
            }

            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!isRunning) {
                        // Continue draining until EOS arrives
                    }
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (videoTrackIndex < 0) {
                            videoTrackIndex = muxer?.addTrack(encoder.outputFormat) ?: -1
                            maybeStartMuxerLocked()
                        }
                    }
                }
                index >= 0 -> {
                    val outputBuffer = encoder.getOutputBuffer(index)
                    if (outputBuffer != null) {
                        val isCodecConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (!isCodecConfig && bufferInfo.size > 0 && !isPaused) {
                            waitForMuxerStart()
                            if (muxerStarted) {
                                val pausedUs = totalPausedNs / 1000L
                                val rawAdj = (bufferInfo.presentationTimeUs - pausedUs).coerceAtLeast(0L)
                                val monotonicPts = max(rawAdj, lastVideoPtsUs + 1L)
                                lastVideoPtsUs = monotonicPts
                                bufferInfo.presentationTimeUs = monotonicPts

                                outputBuffer.position(bufferInfo.offset)
                                outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                synchronized(muxerLock) {
                                    if (muxerStarted) {
                                        muxer?.writeSampleData(videoTrackIndex, outputBuffer, bufferInfo)
                                    }
                                }
                            }
                        }
                    }
                    encoder.releaseOutputBuffer(index, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    private fun feedAudioLoop(chunkBytes: Int) {
        val encoder = audioEncoder ?: return
        val intRec = internalAudioRecord ?: return
        val micRec = micAudioRecord

        val sampleCount = (chunkBytes / 2).coerceAtLeast(512)
        val internalShorts = ShortArray(sampleCount)
        val micShorts = if (micRec != null) ShortArray(sampleCount) else null
        val mixedBytes = ByteArray(sampleCount * 2)

        var totalSamplesFed = 0L

        while (isRunning) {
            val readInt = intRec.read(internalShorts, 0, sampleCount)
            val readMic = if (micRec != null && micShorts != null) {
                micRec.read(micShorts, 0, sampleCount)
            } else {
                0
            }

            if (readInt <= 0) continue
            if (isPaused) continue

            val validCount = if (micRec != null && readMic > 0) {
                minOf(readInt, readMic)
            } else {
                readInt
            }

            val byteBuffer = ByteBuffer.wrap(mixedBytes).order(ByteOrder.LITTLE_ENDIAN)
            if (micShorts != null && readMic > 0) {
                for (i in 0 until validCount) {
                    val mixed = (internalShorts[i].toInt() + micShorts[i].toInt())
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                    byteBuffer.putShort(mixed)
                }
            } else {
                for (i in 0 until validCount) {
                    byteBuffer.putShort(internalShorts[i])
                }
            }

            val byteLen = validCount * 2
            var offset = 0
            while (offset < byteLen && isRunning) {
                val inputIdx = try {
                    encoder.dequeueInputBuffer(10_000L)
                } catch (_: Exception) {
                    -1
                }
                if (inputIdx < 0) continue
                val inBuf = encoder.getInputBuffer(inputIdx) ?: break
                inBuf.clear()
                val toWrite = minOf(inBuf.remaining(), byteLen - offset)
                inBuf.put(mixedBytes, offset, toWrite)

                val ptsUs = (totalSamplesFed * 1_000_000L) / 44_100L
                encoder.queueInputBuffer(inputIdx, 0, toWrite, ptsUs, 0)
                totalSamplesFed += (toWrite / 2)
                offset += toWrite
            }
        }

        // Send EOS to audio encoder
        try {
            val inputIdx = encoder.dequeueInputBuffer(10_000L)
            if (inputIdx >= 0) {
                val ptsUs = (totalSamplesFed * 1_000_000L) / 44_100L
                encoder.queueInputBuffer(inputIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
        } catch (_: Exception) {
        }
    }

    private fun drainAudioLoop() {
        val encoder = audioEncoder ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        var lastAudioPtsUs = -1L

        while (true) {
            val index = try {
                encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
            } catch (_: Exception) {
                break
            }

            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!isRunning && audioFeedThread?.isAlive == false) {
                        // Keep draining until EOS
                    }
                }
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (audioTrackIndex < 0) {
                            audioTrackIndex = muxer?.addTrack(encoder.outputFormat) ?: -1
                            maybeStartMuxerLocked()
                        }
                    }
                }
                index >= 0 -> {
                    val outputBuffer = encoder.getOutputBuffer(index)
                    if (outputBuffer != null) {
                        val isCodecConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (!isCodecConfig && bufferInfo.size > 0) {
                            waitForMuxerStart()
                            if (muxerStarted) {
                                val monotonicPts = max(bufferInfo.presentationTimeUs, lastAudioPtsUs + 1L)
                                lastAudioPtsUs = monotonicPts
                                bufferInfo.presentationTimeUs = monotonicPts

                                outputBuffer.position(bufferInfo.offset)
                                outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                synchronized(muxerLock) {
                                    if (muxerStarted) {
                                        muxer?.writeSampleData(audioTrackIndex, outputBuffer, bufferInfo)
                                    }
                                }
                            }
                        }
                    }
                    encoder.releaseOutputBuffer(index, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    private fun maybeStartMuxerLocked() {
        if (!muxerStarted && videoTrackIndex >= 0 && audioTrackIndex >= 0) {
            muxer?.start()
            muxerStarted = true
            muxerLock.notifyAll()
        }
    }

    private fun waitForMuxerStart() {
        if (muxerStarted) return
        synchronized(muxerLock) {
            var attempts = 0
            while (!muxerStarted && isRunning && attempts < 20) {
                muxerLock.wait(50L)
                attempts++
            }
        }
    }
}
