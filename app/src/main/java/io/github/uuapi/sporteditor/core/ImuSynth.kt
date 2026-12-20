package io.github.uuapi.sporteditor.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure synthetic IMU values for the REPLACE delivery mode (T5). All functions return fresh
 * arrays so callers can hand them straight to `SensorEvent.values`.
 */
object ImuSynth {

    private const val GRAVITY = 9.81f

    /** Sampling tick in nanoseconds → frequency in Hz, clamped to a sane range. */
    fun cadenceHz(cadenceStepsPerMinute: Int): Float =
        (if (cadenceStepsPerMinute <= 0) 60 else cadenceStepsPerMinute)
            .coerceIn(30, 240) / 60f

    fun accel(timeNanos: Long, cadenceStepsPerMinute: Int): FloatArray {
        val hz = cadenceHz(cadenceStepsPerMinute)
        val t = timeNanos / 1_000_000_000.0
        val phase = 2.0 * PI * hz * t
        val amplitude = 1.2f + 0.4f * sin(phase * 0.5).toFloat()
        val ax = (amplitude * sin(phase)).toFloat()
        val ay = (amplitude * cos(phase)).toFloat()
        return floatArrayOf(ax, ay, GRAVITY + 0.35f * sin(phase * 2.0).toFloat())
    }

    fun gyro(timeNanos: Long, cadenceStepsPerMinute: Int): FloatArray {
        val hz = cadenceHz(cadenceStepsPerMinute)
        val t = timeNanos / 1_000_000_000.0
        val phase = 2.0 * PI * hz * t
        return floatArrayOf((0.15 * sin(phase)).toFloat(), (0.12 * cos(phase)).toFloat(), (0.08 * sin(phase * 0.5)).toFloat())
    }

    fun rotationVector(timeNanos: Long, cadenceStepsPerMinute: Int): FloatArray {
        val hz = cadenceHz(cadenceStepsPerMinute)
        val t = timeNanos / 1_000_000_000.0
        val angle = 0.25 * sin(2.0 * PI * hz * t)
        // Unit quaternion around the Z axis with a small X tilt.
        val half = angle / 2.0
        val w = cos(half).toFloat()
        val z = sin(half).toFloat()
        val x = (0.02 * w)
        val y = (0.01 * w)
        val norm = kotlin.math.sqrt(x * x + y * y + w * w + z * z)
        return floatArrayOf((x / norm).toFloat(), (y / norm).toFloat(), (z / norm).toFloat(), (w / norm).toFloat())
    }

    /** Slowly varying altitude in metres, so pressure and altitude stay consistent. */
    fun altitude(timeNanos: Long): Float {
        val t = timeNanos / 1_000_000_000.0
        return (45.0 + 2.5 * sin(2.0 * PI * t / 180.0) + 0.4 * sin(2.0 * PI * t / 17.0)).toFloat()
    }

    /** Standard-atmosphere pressure (hPa) derived from [altitude]: h=0 -> 1013.25 hPa. */
    fun pressure(timeNanos: Long): Float {
        val h = altitude(timeNanos).toDouble().coerceIn(-500.0, 9000.0)
        return (1013.25 * Math.pow(1.0 - 2.25577e-5 * h, 5.25588)).toFloat()
    }
}
