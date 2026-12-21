package io.github.uuapi.sporteditor.core

/**
 * Pure step-rewrite math. Kept free of Android types so it can be unit tested on the JVM
 * and reused verbatim by the sensor hooks.
 */
object StepEngine {

    /** Result of one legacy rewritten step event plus the next ladder counter. */
    data class StepResult(val value: Float, val counter: Int)

    /**
     * Persistent per-day state for the daily-budget transformer (T3).
     *
     * @property epochDay          local date as `LocalDate.toEpochDay()`
     * @property baselineRaw       raw reading at the start of the day
     * @property lastRaw           last raw reading seen (detects sensor resets)
     * @property dayStartReported  reported value at the start of the day (carries yesterday's total)
     * @property lastReported      last value reported to the target app (never decreases)
     * @property dailyBudget       today's budget (dailyLimit + jitter)
     * @property autoCount         AUTO events used today
     * @property elapsedRealtime   `SystemClock.elapsedRealtime()` when the state was written
     * @property initialized       false for a zero value
     */
    data class DailyStepState(
        val epochDay: Long = 0L,
        val baselineRaw: Float = 0f,
        val lastRaw: Float = 0f,
        val dayStartReported: Float = 0f,
        val lastReported: Float = 0f,
        val dailyBudget: Int = 0,
        val autoCount: Int = 0,
        val elapsedRealtime: Long = 0L,
        val rawDeltaOffset: Float = 0f,
        val initialized: Boolean = false,
    )

    /** Output of [transformDaily]: the value to report and the state to persist. */
    data class DailyResult(val value: Float, val state: DailyStepState)

    /** Upper bound of the reported counter before it is allowed to restart from zero on a new day. */
    const val MAX_ABSOLUTE_COUNTER = 10_000_000f

    /** `DailyStateStore` key of the unified REWRITE stream (counter + detector share one value). */
    const val UNIFIED_STATE_KEY = -2

    /** `DailyStateStore` key of the synthetic REPLACE stream. */
    const val SYNTH_STATE_KEY = -1

    /** Whether hooks should rewrite values at [hour] under [config]. */
    fun isActive(config: StepConfig, hour: Int): Boolean =
        config.enabled && config.m >= StepConfig.MIN_M && hour < config.endHour

    /**
     * Deterministic per-day extra budget in `0..jitter`. Same day + same seed always returns the
     * same value, so a process restart does not re-roll the budget.
     */
    fun dailyJitter(jitter: Int, epochDay: Long, seed: String = ""): Int {
        if (jitter <= 0) return 0
        val h = (epochDay * 31L + seed.hashCode().toLong()) * 0x9E3779B1L
        val positive = (h xor (h ushr 32)).toInt() and Int.MAX_VALUE
        return positive % (jitter + 1)
    }

    /**
     * Daily-budget transformer used by the sensor/replace pipelines.
     *
     * - [incremental] = true for `TYPE_STEP_DETECTOR` (each event carries 1 step) and false for
     *   `TYPE_STEP_COUNTER` (absolute counter since boot).
     * - The reported value only moves forward: across midnight, device reboots and sensor
     *   resets it continues from [DailyStepState.lastReported].
     * - Lowering the daily limit mid-day takes effect immediately (the value freezes), raising it
     *   resumes growth; the value never jumps backwards.
     */
    fun transformDaily(
        raw: Float,
        config: StepConfig,
        previous: DailyStepState?,
        epochDay: Long,
        elapsedRealtime: Long,
        hour: Int,
        incremental: Boolean = false,
        seed: String = "",
    ): DailyResult {
        val cfg = config.normalized()
        if (!isActive(cfg, hour) || !raw.isFinite() || raw < 0f) {
            // Pass through untouched but keep a fresh baseline so enabling later starts cleanly.
            val reset = DailyStepState(
                epochDay = epochDay,
                baselineRaw = raw,
                lastRaw = raw,
                dayStartReported = raw,
                lastReported = raw,
                dailyBudget = 0,
                autoCount = 0,
                elapsedRealtime = elapsedRealtime,
                rawDeltaOffset = 0f,
                initialized = true,
            )
            return DailyResult(raw, reset)
        }

        var st = previous?.takeIf { it.initialized } ?: DailyStepState(
            epochDay = epochDay,
            baselineRaw = raw,
            lastRaw = raw,
            // REPLACE is an absolute target value, not a delta over the hardware counter: a fresh
            // stream must start from 0 so the first event can report `m` even when the real
            // counter is already larger than `m`.
            dayStartReported = if (cfg.mode == StepMode.REPLACE) 0f else raw,
            lastReported = if (cfg.mode == StepMode.REPLACE) 0f else raw,
            dailyBudget = 0,
            autoCount = 0,
            elapsedRealtime = elapsedRealtime,
            initialized = true,
        )

        // Day rollover: by default carry the absolute reported value so the app never sees a
        // backward jump; with dailyReset the reported value restarts from 0 for the new day.
        if (st.epochDay != epochDay) {
            val carry = when {
                cfg.dailyReset -> 0f
                st.lastReported >= MAX_ABSOLUTE_COUNTER -> 0f
                else -> st.lastReported
            }
            st = st.copy(
                epochDay = epochDay,
                baselineRaw = raw,
                lastRaw = raw,
                dayStartReported = carry,
                lastReported = carry,
                dailyBudget = 0,
                autoCount = 0,
                rawDeltaOffset = 0f,
            )
        }

        val budget = (cfg.dailyLimit + dailyJitter(cfg.jitter, epochDay, seed)).coerceAtLeast(0)

        // Device reboot (elapsedRealtime restarted) or raw sensor reset: rebase without losing the
        // already accumulated raw delta (kept in rawDeltaOffset) or the reported progress.
        if (st.elapsedRealtime > 0L && elapsedRealtime in 1 until st.elapsedRealtime) {
            val accumulated = st.rawDeltaOffset + (st.lastRaw - st.baselineRaw).coerceAtLeast(0f)
            st = st.copy(rawDeltaOffset = accumulated, baselineRaw = raw, lastRaw = raw)
        } else if (!incremental && raw < st.lastRaw) {
            val accumulated = st.rawDeltaOffset + (st.lastRaw - st.baselineRaw).coerceAtLeast(0f)
            st = st.copy(rawDeltaOffset = accumulated, baselineRaw = raw, lastRaw = raw)
        }

        val rawDelta = if (incremental) {
            raw.coerceAtLeast(0f)
        } else {
            (st.rawDeltaOffset + (raw - st.baselineRaw)).coerceAtLeast(0f)
        }
        val ceiling = st.dayStartReported + budget
        val previousReported = st.lastReported

        var nextReported: Float
        var autoCount = st.autoCount
        if (incremental) {
            // STEP_DETECTOR: every event carries one step, so grow relative to the last reported value.
            nextReported = when (cfg.mode) {
                StepMode.MULTIPLY -> previousReported + raw * cfg.m
                StepMode.ADD -> previousReported + raw + cfg.m
                StepMode.AUTO -> {
                    autoCount += 1
                    previousReported + cfg.m
                }
                StepMode.REPLACE -> cfg.m.toFloat()
            }
        } else {
            when (cfg.mode) {
                StepMode.MULTIPLY -> nextReported = st.dayStartReported + rawDelta * cfg.m
                StepMode.ADD -> nextReported = st.dayStartReported + rawDelta + cfg.m
                StepMode.AUTO -> {
                    nextReported = previousReported + cfg.m
                    autoCount += 1
                }
                StepMode.REPLACE -> nextReported = cfg.m.toFloat()
            }
        }
        nextReported = nextReported.coerceAtMost(ceiling).coerceAtLeast(previousReported)

        val next = st.copy(
            baselineRaw = st.baselineRaw,
            lastRaw = if (incremental) st.lastRaw else maxOf(st.lastRaw, raw),
            lastReported = nextReported,
            dailyBudget = budget,
            autoCount = autoCount,
            elapsedRealtime = elapsedRealtime,
            rawDeltaOffset = st.rawDeltaOffset,
            initialized = true,
        )
        return DailyResult(nextReported, next)
    }

    /**
     * Legacy single-step rewrite (kept for the pre-daily tests and as a pure reference).
     * Auto mode grows by a ladder: event 1 adds `m * 0`, event 2 adds `m * 1`, ...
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
}
