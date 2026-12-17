package io.github.uuapi.sporteditor.core

/**
 * Per-target step editing configuration. Mirrors the settings table of the original
 * Sport Editor (m / max / is_auto / is_on / end_time) with clearer names.
 *
 * @property m       step increment per sensor event (auto mode) or multiplier (ratio mode)
 * @property max     upper bound; no rewritten value is allowed to exceed it
 * @property auto    true = ladder increment `value + m * n`, false = multiply `value * m`
 * @property enabled master switch for this target
 * @property endHour hour of day (0..24) after which editing stops
 */
data class StepConfig(
    val m: Int = DEFAULT_M,
    val max: Int = DEFAULT_MAX,
    val auto: Boolean = true,
    val enabled: Boolean = true,
    val endHour: Int = DEFAULT_END_HOUR,
) {
    fun normalized(): StepConfig = copy(
        m = m.coerceIn(MIN_M, MAX_M),
        max = max.coerceIn(MIN_MAX, MAX_MAX),
        endHour = endHour.coerceIn(0, 24),
    )

    companion object {
        const val DEFAULT_M = 100
        const val DEFAULT_MAX = 80_000
        const val DEFAULT_END_HOUR = 23

        const val MIN_M = 1
        const val MAX_M = 10_000
        const val MIN_MAX = 1_000
        const val MAX_MAX = 1_000_000

        val DEFAULT = StepConfig()
    }
}
