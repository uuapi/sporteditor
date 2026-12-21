package io.github.uuapi.sporteditor.hook

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.module.TargetContext

/**
 * Persists [StepEngine.DailyStepState] per (target package, sensor type) inside the target
 * application's private SharedPreferences so progress survives process death and reboots.
 * All operations fail-open: a missing context or a storage error just returns null / ignores.
 */
class DailyStateStore(private val packageName: String) {

    private fun prefs(): SharedPreferences? =
        runCatching {
            TargetContext.current()?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()

    private fun prefix(type: Int) = "$packageName.$type."

    fun load(type: Int): StepEngine.DailyStepState? {
        val p = prefs() ?: return null
        return runCatching {
            val key = prefix(type)
            if (p.getInt(key + "schema", 0) != SCHEMA) return null
            StepEngine.DailyStepState(
                epochDay = p.getLong(key + "day", 0L),
                baselineRaw = p.getFloat(key + "baseline", 0f),
                lastRaw = p.getFloat(key + "lastRaw", 0f),
                dayStartReported = p.getFloat(key + "dayStart", 0f),
                lastReported = p.getFloat(key + "lastReported", 0f),
                dailyBudget = p.getInt(key + "budget", 0),
                autoCount = p.getInt(key + "autoCount", 0),
                elapsedRealtime = p.getLong(key + "elapsed", 0L),
                rawDeltaOffset = p.getFloat(key + "rawOffset", 0f),
                initialized = p.getBoolean(key + "valid", false),
            )
        }.getOrNull()
    }

    fun save(type: Int, state: StepEngine.DailyStepState) {
        val p = prefs() ?: return
        runCatching {
            val key = prefix(type)
            p.edit {
                putInt(key + "schema", SCHEMA)
                putBoolean(key + "valid", state.initialized)
                putLong(key + "day", state.epochDay)
                putFloat(key + "baseline", state.baselineRaw)
                putFloat(key + "lastRaw", state.lastRaw)
                putFloat(key + "dayStart", state.dayStartReported)
                putFloat(key + "lastReported", state.lastReported)
                putInt(key + "budget", state.dailyBudget)
                putInt(key + "autoCount", state.autoCount)
                putLong(key + "elapsed", state.elapsedRealtime)
                putFloat(key + "rawOffset", state.rawDeltaOffset)
            }
        }
    }

    private companion object {
        const val PREFS_NAME = "sporteditor_state"
        const val SCHEMA = 3
    }
}
