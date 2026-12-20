package io.github.uuapi.sporteditor.hook

import android.hardware.Sensor
import android.os.SystemClock
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.core.StepMode
import java.time.LocalDate

/**
 * Unified REWRITE-mode step stream shared by `STEP_COUNTER` and `STEP_DETECTOR`.
 *
 * v1.2.0 kept one `DailyStepState` per sensor type, so an app that registered both counter and
 * detector could observe two diverging reported values. This class merges both sensors into a
 * single virtual raw counter:
 *  - a counter event advances `virtualRaw` by the real hardware delta (`raw - lastCounterRaw`);
 *  - a detector event adds its step (`values[0]`, normally 1.0) only when no counter event has
 *    been seen for [COUNTER_AUTHORITY_MS], so a listener registered for both is not doubled;
 *  - `StepEngine.transformDaily` runs once on `virtualRaw` and its result is written back to both
 *    sensor types, persisted under [StepEngine.UNIFIED_STATE_KEY].
 */
internal class StepSource(
    private val packageName: String,
    private val store: DailyStateStore,
) {
    private var state: StepEngine.DailyStepState? = null
    private var loaded = false
    private var virtualRaw = 0f
    private var lastCounterRaw: Float? = null
    private var lastCounterAt = 0L

    /**
     * Rewrites one step event. The caller has already verified [StepEngine.isActive].
     *
     * @param type [Sensor.TYPE_STEP_COUNTER] or [Sensor.TYPE_STEP_DETECTOR]
     * @param raw  original `values[0]`
     * @return the reported value to write back into `values[0]`
     */
    fun rewrite(type: Int, raw: Float, cfg: StepConfig, hour: Int): Float {
        val now = SystemClock.elapsedRealtime()
        if (!loaded) {
            val stored = store.load(StepEngine.UNIFIED_STATE_KEY)
            if (stored != null && stored.initialized) {
                state = stored
                virtualRaw = stored.lastRaw
            }
            loaded = true
        }

        val day = LocalDate.now().toEpochDay()
        val fresh = state == null
        var advanced = false

        if (type == Sensor.TYPE_STEP_COUNTER) {
            val previous = lastCounterRaw
            if (fresh && virtualRaw == 0f) {
                // Fresh stream: seed from the hardware counter so the first reported value is the
                // real cumulative count instead of 0; a baseline event is not a step.
                virtualRaw = raw.coerceAtLeast(0f)
                lastCounterRaw = raw
                lastCounterAt = now
                if (cfg.mode != StepMode.REPLACE) {
                    val baseline = StepEngine.DailyStepState(
                        epochDay = day,
                        baselineRaw = virtualRaw,
                        lastRaw = virtualRaw,
                        dayStartReported = virtualRaw,
                        lastReported = virtualRaw,
                        dailyBudget = 0,
                        autoCount = 0,
                        elapsedRealtime = now,
                        rawDeltaOffset = 0f,
                        initialized = true,
                    )
                    state = baseline
                    store.save(StepEngine.UNIFIED_STATE_KEY, baseline)
                    return virtualRaw
                }
                advanced = true
            } else if (previous == null) {
                // State restored from storage (or seeded by a detector first): adopt the hardware
                // value silently; real steps taken while the process was dead are not counted.
                lastCounterRaw = raw
                lastCounterAt = now
            } else {
                lastCounterAt = now
                if (raw > previous) {
                    virtualRaw += raw - previous
                    advanced = true
                }
                lastCounterRaw = raw
            }
        } else {
            // Detector-only apps count every step; when the counter is also active it is
            // authoritative. An ignored detector event must not advance AUTO-m mode either.
            if (now - lastCounterAt < COUNTER_AUTHORITY_MS) {
                return state?.lastReported ?: raw
            }
            val delta = raw.coerceAtLeast(0f)
            if (delta > 0f) {
                virtualRaw += delta
                advanced = true
            }
        }

        if (!advanced && !fresh) return state?.lastReported ?: raw
        if (!advanced && fresh) {
            // A detector event with zero value (or a repeated baseline) still initialises state.
            val init = StepEngine.DailyStepState(
                epochDay = day,
                baselineRaw = virtualRaw,
                lastRaw = virtualRaw,
                dayStartReported = virtualRaw,
                lastReported = virtualRaw,
                dailyBudget = 0,
                autoCount = 0,
                elapsedRealtime = now,
                rawDeltaOffset = 0f,
                initialized = true,
            )
            state = init
            store.save(StepEngine.UNIFIED_STATE_KEY, init)
            return virtualRaw
        }

        val previousState = state
        val result = StepEngine.transformDaily(
            raw = virtualRaw,
            config = cfg,
            previous = previousState,
            epochDay = day,
            elapsedRealtime = now,
            hour = hour,
            incremental = false,
            seed = "$packageName.unified",
        )
        state = result.state
        if (previousState == null ||
            previousState.epochDay != result.state.epochDay ||
            previousState.lastReported != result.state.lastReported
        ) {
            store.save(StepEngine.UNIFIED_STATE_KEY, result.state)
        }
        return result.value
    }

    private companion object {
        const val COUNTER_AUTHORITY_MS = 2_000L
    }
}
