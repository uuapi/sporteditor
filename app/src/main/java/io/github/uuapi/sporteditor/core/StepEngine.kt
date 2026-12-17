package io.github.uuapi.sporteditor.core

/**
 * Pure step-rewrite math. Kept free of Android types so it can be unit tested on the JVM
 * and reused verbatim by the sensor hooks.
 */
object StepEngine {

    /** Result of one rewritten step event plus the next ladder counter. */
    data class StepResult(val value: Float, val counter: Int)

    /** Whether hooks should rewrite values at [hour] under [config]. */
    fun isActive(config: StepConfig, hour: Int): Boolean =
        config.enabled && config.m >= StepConfig.MIN_M && hour < config.endHour

    /**
     * Rewrites a single step counter / detector value.
     *
     * Auto mode grows by a ladder: event 1 adds `m * 0`, event 2 adds `m * 1`, ... which is the
     * behaviour of the original module (`value + m * n <= max`, otherwise reset the ladder).
     * Ratio mode multiplies the reported value and leaves it untouched above `max`.
     */
    fun nextStep(value: Float, config: StepConfig, counter: Int, hour: Int): StepResult {
        if (!isActive(config, hour)) return StepResult(value, counter)
        if (config.auto) {
            val ladder = counter.coerceAtLeast(0)
            val candidate = value + config.m * ladder
            return if (candidate <= config.max) {
                StepResult(candidate, ladder + 1)
            } else {
                StepResult(value, 0)
            }
        }
        val scaled = value * config.m
        return if (scaled <= config.max) StepResult(scaled, counter) else StepResult(value, 0)
    }

    /**
     * Perturbs accelerometer x/y/z so pedometer algorithms relying on peak detection keep
     * counting while the device is stationary. [tick] is 1-based and increments per event.
     */
    fun applyAccel(values: FloatArray, tick: Int) {
        if (values.size < 3) return
        when {
            tick % 3 == 0 -> {
                values[0] *= 100f
                values[1] -= 10f
            }
            tick % 2 == 0 -> {
                values[0] *= 1000f
                values[2] -= 20f
                values[1] -= 5f
            }
            else -> {
                values[0] *= 10f
                values[2] += 20f
                values[1] -= 15f
            }
        }
    }
}
