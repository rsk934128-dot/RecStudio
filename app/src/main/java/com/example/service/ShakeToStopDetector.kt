package com.example.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.model.ShakeSensitivity
import kotlin.math.sqrt

class ShakeToStopDetector(
    private val context: Context,
    private val onShakeDetected: () -> Unit
) : SensorEventListener {

    private val sensorManager: SensorManager? =
        context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var active = false
    private var gThreshold = ShakeSensitivity.NORMAL.gThreshold
    private var armedAtMs = 0L
    private var lastPeakMs = 0L
    private var peakCount = 0
    private var triggered = false

    val isHardwareSupported: Boolean
        get() = accelerometer != null

    fun start(sensitivity: ShakeSensitivity) {
        gThreshold = sensitivity.gThreshold
        val sensor = accelerometer ?: return
        if (active) return

        triggered = false
        peakCount = 0
        lastPeakMs = 0L
        armedAtMs = SystemClock.elapsedRealtime() + STARTUP_GRACE_MS
        active = sensorManager?.registerListener(
            this,
            sensor,
            SensorManager.SENSOR_DELAY_GAME
        ) == true
    }

    fun updateSensitivity(sensitivity: ShakeSensitivity) {
        gThreshold = sensitivity.gThreshold
    }

    fun stop() {
        if (!active) return
        active = false
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!active || triggered || event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) {
            return
        }

        val now = SystemClock.elapsedRealtime()
        if (now < armedAtMs) return

        val gx = event.values[0] / SensorManager.GRAVITY_EARTH
        val gy = event.values[1] / SensorManager.GRAVITY_EARTH
        val gz = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(gx * gx + gy * gy + gz * gz)

        if (gForce < gThreshold) return

        if (now - lastPeakMs < PEAK_DEBOUNCE_MS) {
            return
        }

        if (now - lastPeakMs > SHAKE_WINDOW_MS) {
            peakCount = 0
        }

        lastPeakMs = now
        peakCount += 1

        if (peakCount >= REQUIRED_PEAKS) {
            triggered = true
            stop()
            vibrateConfirmation()
            onShakeDetected()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun vibrateConfirmation() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(70L)
            }
        }
    }

    companion object {
        private const val STARTUP_GRACE_MS = 1_200L
        private const val PEAK_DEBOUNCE_MS = 160L
        private const val SHAKE_WINDOW_MS = 750L
        private const val REQUIRED_PEAKS = 2
    }
}
