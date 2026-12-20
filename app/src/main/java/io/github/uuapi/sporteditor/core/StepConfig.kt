package io.github.uuapi.sporteditor.core

/**
 * Per-target step editing configuration.
 *
 * Legacy fields from the original module (`m / max / is_auto / is_on / end_time`) are kept so
 * existing remote preferences stay readable. The newer fields default to legacy behaviour:
 *
 * @property m           step increment (ADD / AUTO), multiplier (MULTIPLY) or fixed value (REPLACE)
 * @property max         upper bound for a single rewritten value (legacy) and default daily budget
 * @property auto        legacy mode flag; [mode] defaults from it when absent
 * @property enabled     master switch for this target; **default off** (opt-in per app / default)
 * @property endHour     hour of day (0..24) after which editing stops
 * @property mode        step mode; defaults to [StepMode.AUTO] / [StepMode.MULTIPLY] from [auto]
 * @property delivery    REWRITE (edit real events) or REPLACE (own the event stream)
 * @property dailyLimit  per-day budget; defaults to [max]
 * @property jitter      per-day random extra budget (0..jitter)
 * @property cadence     synthetic cadence in steps per minute for [DeliveryMode.REPLACE] (0 = 60)
 * @property simulate    sensor virtualization mode
 * @property dailyReset  when true, a new day restarts the reported value from 0 (default carries
 *                       yesterday's total so the counter never jumps backwards)
 */
data class StepConfig(
    val m: Int = DEFAULT_M,
    val max: Int = DEFAULT_MAX,
    val auto: Boolean = true,
    val enabled: Boolean = false,
    val endHour: Int = DEFAULT_END_HOUR,
    val mode: StepMode = if (auto) StepMode.AUTO else StepMode.MULTIPLY,
    val delivery: DeliveryMode = DeliveryMode.REWRITE,
    val dailyLimit: Int = max,
    val jitter: Int = DEFAULT_JITTER,
    val cadence: Int = 0,
    val simulate: SimulateMode = SimulateMode.OFF,
    val dailyReset: Boolean = false,
) {
    fun normalized(): StepConfig {
        // REPLACE uses m as an absolute target (up to 1,000,000); other modes are multipliers/increments.
        val safeM = if (mode == StepMode.REPLACE) {
            m.coerceIn(MIN_M, MAX_MAX)
        } else {
            m.coerceIn(MIN_M, MAX_M)
        }
        return copy(
            m = safeM,
            max = max.coerceIn(MIN_MAX, MAX_MAX),
            dailyLimit = dailyLimit.coerceIn(MIN_DAILY_LIMIT, MAX_MAX),
            endHour = endHour.coerceIn(0, 24),
            jitter = jitter.coerceIn(0, MAX_JITTER),
            cadence = cadence.coerceIn(0, MAX_CADENCE),
        )
    }

    /** Keeps legacy `auto` in sync when a caller only changes [mode]. */
    fun withMode(newMode: StepMode): StepConfig = copy(mode = newMode, auto = newMode == StepMode.AUTO)

    companion object {
        const val DEFAULT_M = 100
        const val DEFAULT_MAX = 80_000
        const val DEFAULT_END_HOUR = 23
        const val DEFAULT_JITTER = 100

        const val MIN_M = 1
        const val MAX_M = 10_000
        const val MIN_MAX = 1_000
        const val MAX_MAX = 1_000_000
        const val MIN_DAILY_LIMIT = 100
        const val MAX_JITTER = 1_000
        const val MAX_CADENCE = 240

        val DEFAULT = StepConfig()
    }
}
