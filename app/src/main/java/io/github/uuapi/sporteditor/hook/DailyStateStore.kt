package io.github.uuapi.sporteditor.hook

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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

    /**
     * Persists [state] with write coalescing: step events can arrive many times per second, so
     * writes are throttled to at most one per [MIN_PERSIST_INTERVAL_MS] per stream and a trailing
     * write is scheduled for the latest state. Day changes and the first write are immediate.
     */
    @Synchronized
    fun save(type: Int, state: StepEngine.DailyStepState) {
        val now = SystemClock.elapsedRealtime()
        val lastAt = lastPersistedAt[type]
        val dayChanged = lastPersistedDay[type] != state.epochDay
        if (lastAt == null || dayChanged || now - lastAt >= MIN_PERSIST_INTERVAL_MS) {
            pending.remove(type)
            writeState(type, state)
            lastPersistedAt[type] = now
            lastPersistedDay[type] = state.epochDay
        } else {
            pending[type] = state
            scheduleFlushLocked(MIN_PERSIST_INTERVAL_MS - (now - lastAt))
        }
    }

    @Synchronized
    private fun flushPending() {
        flushScheduled = false
        val now = SystemClock.elapsedRealtime()
        if (pending.isEmpty()) return
        val iterator = pending.entries.iterator()
        while (iterator.hasNext()) {
            val (type, state) = iterator.next()
            iterator.remove()
            writeState(type, state)
            lastPersistedAt[type] = now
            lastPersistedDay[type] = state.epochDay
        }
    }

    private fun scheduleFlushLocked(delayMs: Long) {
        if (flushScheduled) return
        val handler = runCatching { Handler(Looper.getMainLooper()) }.getOrNull()
        if (handler == null) {
            flushPending()
            return
        }
        flushScheduled = true
        runCatching { handler.postDelayed(flushRunnable, delayMs.coerceAtLeast(1L)) }
            .onFailure {
                flushScheduled = false
                flushPending()
            }
    }

    private fun writeState(type: Int, state: StepEngine.DailyStepState) {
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

    private val pending = HashMap<Int, StepEngine.DailyStepState>()
    private val lastPersistedAt = HashMap<Int, Long>()
    private val lastPersistedDay = HashMap<Int, Long>()
    private var flushScheduled = false
    private val flushRunnable = Runnable { flushPending() }

    private companion object {
        const val PREFS_NAME = "sporteditor_state"
        const val SCHEMA = 3
        const val MIN_PERSIST_INTERVAL_MS = 2_000L
    }

}
