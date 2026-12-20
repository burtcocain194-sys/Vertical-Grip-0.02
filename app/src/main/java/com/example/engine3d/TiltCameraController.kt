package com.example.engine3d

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

enum class CameraPitchStop(val degrees: Float, val label: String) {
    LOW(-28f, "Von unten"),
    FRONT(-2f, "Frontal"),
    HIGH(30f, "Von oben");

    fun step(delta: Int): CameraPitchStop {
        val idx = (ordinal + delta).coerceIn(0, entries.lastIndex)
        return entries[idx]
    }
}

enum class CameraYawStop(val degrees: Float, val label: String) {
    LEFT(-48f, "Links"),
    CENTER(0f, "Mitte"),
    RIGHT(48f, "Rechts");

    fun step(delta: Int): CameraYawStop {
        val idx = (ordinal + delta).coerceIn(0, entries.lastIndex)
        return entries[idx]
    }
}

/**
 * Sensitive tilt-flick camera controller switching smoothly between exactly 3 locked stops per axis:
 * - Pitch (X gyro / Z accel): LOW (von unten), FRONT (frontal), HIGH (von oben)
 * - Yaw (Y gyro / X accel): LEFT (links), CENTER (mitte), RIGHT (rechts)
 */
class TiltCameraController(
    context: Context,
    private val onPitchStep: (delta: Int) -> Unit,
    private val onYawStep: (delta: Int) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var lastTriggerMs = 0L
    private var lastGyroMs = 0L
    private var baseAx = 0f
    private var baseAz = 0f
    private var accelInitialized = false

    fun start() {
        val sm = sensorManager ?: return
        gyroSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        accelSensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val now = System.currentTimeMillis()

        when (event.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                val gx = event.values[0] // Pitch angular speed (rad/s)
                val gy = event.values[1] // Yaw angular speed (rad/s)
                val gz = event.values[2] // Roll tilt (can assist yaw when turning phone sideways)
                val effectiveYaw = if (abs(gy) >= abs(gz) * 0.85f) gy else -gz
                if (abs(gx) + abs(gy) + abs(gz) > 0.08f) {
                    lastGyroMs = now
                }
                if (now - lastTriggerMs < 320L) return

                val thresh = 0.55f // Sensitive crisp wrist flick (~31 deg/s)
                if (abs(gx) > thresh && abs(gx) >= abs(effectiveYaw) * 1.05f) {
                    lastTriggerMs = now
                    onPitchStep(if (gx > 0f) 1 else -1)
                } else if (abs(effectiveYaw) > thresh) {
                    lastTriggerMs = now
                    onYawStep(if (effectiveYaw > 0f) 1 else -1)
                }
            }

            Sensor.TYPE_ACCELEROMETER -> {
                val ax = event.values[0]
                val az = event.values[2]
                if (!accelInitialized) {
                    baseAx = ax
                    baseAz = az
                    accelInitialized = true
                    return
                }
                val dx = ax - baseAx
                val dz = az - baseAz
                // Gently adapt baseline to player's holding angle without swallowing brisk flicks
                baseAx = baseAx * 0.94f + ax * 0.06f
                baseAz = baseAz * 0.94f + az * 0.06f

                // Skip accelerometer fallback only if live gyroscope fired very recently
                if (gyroSensor != null && now - lastGyroMs < 600L) return
                if (now - lastTriggerMs < 320L) return

                val thresh = 1.05f // Sensitive tilt delta in m/s^2
                if (abs(dz) > thresh && abs(dz) >= abs(dx) * 1.05f) {
                    lastTriggerMs = now
                    onPitchStep(if (dz > 0f) 1 else -1)
                } else if (abs(dx) > thresh) {
                    lastTriggerMs = now
                    onYawStep(if (dx > 0f) -1 else 1)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
