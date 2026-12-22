package com.example.game.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface

/**
 * Gyroscope aiming controller reading screen rotation strictly via DisplayManager
 * for accurate landscape orientation axis mapping.
 */
class GyroController(
    private val context: Context,
    private val onDelta: (yawDeltaDeg: Float, pitchDeltaDeg: Float) -> Unit
) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private val gyroSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private var lastTimestampNs: Long = 0L
    @Volatile var enabled: Boolean = false
    @Volatile var sensitivity: Float = 1.1f

    val isAvailable: Boolean get() = gyroSensor != null

    fun start() {
        val sensor = gyroSensor ?: return
        lastTimestampNs = 0L
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        lastTimestampNs = 0L
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!enabled || event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        if (lastTimestampNs == 0L) {
            lastTimestampNs = event.timestamp
            return
        }
        val dt = ((event.timestamp - lastTimestampNs) * 1e-9f).coerceIn(0f, 0.08f)
        lastTimestampNs = event.timestamp

        val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val rx = event.values[0]
        val ry = event.values[1]
        val (yawRadPerSec, pitchRadPerSec) = when (rotation) {
            Surface.ROTATION_90 -> Pair(rx, -ry)
            Surface.ROTATION_270 -> Pair(-rx, ry)
            Surface.ROTATION_180 -> Pair(-ry, -rx)
            else -> Pair(ry, rx)
        }
        val scale = (180f / Math.PI.toFloat()) * sensitivity * 0.85f * dt
        val dYaw = yawRadPerSec * scale
        val dPitch = pitchRadPerSec * scale
        if (kotlin.math.abs(dYaw) > 0.01f || kotlin.math.abs(dPitch) > 0.01f) {
            onDelta(dYaw, dPitch)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
