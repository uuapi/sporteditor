package io.github.uuapi.sporteditor.core

/**
 * Deterministic, realistic daily activity rhythm for synthetic step delivery.
 *
 * Instead of emitting a fixed cadence 24/7 (which looks machine-generated and piles up
 * overnight steps), the day is split into short blocks:
 *  - sleeping hours (23:30–06:30) always rest;
 *  - active windows (06:30–09:00, 11:30–14:00, 17:00–22:30) alternate between walking
 *    bursts and rest blocks;
 *  - transition hours walk less often.
 *
 * Everything is a pure function of (minute index, minute of day, seed), so a process restart
 * reproduces the same rhythm and tests run on the JVM.
 */
object ActivityRhythm {

    private const val SLEEP_START_MIN = 23 * 60 + 30
    private const val SLEEP_END_MIN = 6 * 60 + 30
    private const val BLOCK_MINUTES = 4L

    /** Local minute-of-day windows, inclusive start / exclusive end. */
    private fun windowPercent(minuteOfDay: Int): Int = when (minuteOfDay) {
        in 6 * 60 + 30 until 9 * 60 -> 55      // morning commute / exercise
        in 11 * 60 + 30 until 14 * 60 -> 60    // lunch break
        in 17 * 60 until 22 * 60 + 30 -> 65    // evening walk / run
        in 9 * 60 until 11 * 60 + 30 -> 22     // workday in-between
        in 14 * 60 until 17 * 60 -> 25         // afternoon in-between
        else -> 0                              // sleep
    }

    /**
     * Steps per minute for the current minute.
     *
     * @param epochMinute current wall-clock minute (`System.currentTimeMillis() / 60_000`)
     * @param minuteOfDay local minute of day (0..1439)
     * @param seed        per-package seed so different targets get independent rhythms
     * @param capCadence  optional user cap (steps/minute); 0 lets the rhythm pick 46..104
     * @return 0 while resting / sleeping, otherwise a cadence in 46..104 (capped by [capCadence] when > 0)
     */
    fun cadenceAt(epochMinute: Long, minuteOfDay: Int, seed: String = "", capCadence: Int = 0): Int {
        val pct = windowPercent(minuteOfDay)
        if (pct <= 0) return 0

        val block = Math.floorDiv(epochMinute, BLOCK_MINUTES)
        val blockHash = mix(block, seed.hashCode().toLong(), 0x9E3779B1L)
        val burst = (blockHash ushr 8) % 100 < pct
        if (!burst) return 0

        // Natural variation inside the block + a small warm-up on the first block minute.
        val minuteHash = mix(epochMinute, seed.hashCode().toLong(), 0x85EBCA6BL)
        val base = 46 + ((minuteHash ushr 12) % 59).toInt() // 46..104
        val warmUp = if (Math.floorMod(epochMinute, BLOCK_MINUTES) == 0L) {
            (base * 3) / 4
        } else {
            base
        }
        val upper = if (capCadence > 0) capCadence.coerceIn(20, StepConfig.MAX_CADENCE) else 104
        return warmUp.coerceIn(1, upper)
    }

    /** Rough walking/running speed implied by a cadence, using the stride model below. */
    fun impliedSpeedMps(cadenceStepsPerMinute: Int): Float {
        if (cadenceStepsPerMinute <= 0) return 0f
        val stride = if (cadenceStepsPerMinute < 140) {
            (0.66 + (cadenceStepsPerMinute.coerceAtMost(140) / 140.0) * 0.14).toFloat()
        } else {
            (1.10 + ((cadenceStepsPerMinute - 140).coerceAtMost(60) / 60.0) * 0.24).toFloat()
        }
        return (cadenceStepsPerMinute / 60f) * stride
    }

    /** Whether [epochMinute] falls inside the sleeping window (no synthetic steps at all). */
    fun isSleeping(minuteOfDay: Int): Boolean =
        minuteOfDay >= SLEEP_START_MIN || minuteOfDay < SLEEP_END_MIN

    private fun mix(a: Long, b: Long, c: Long): Long {
        var x = a * c xor b
        x = x xor (x ushr 33)
        x *= -0xae502812aa7333L
        x = x xor (x ushr 33)
        return x and Long.MAX_VALUE
    }
}
