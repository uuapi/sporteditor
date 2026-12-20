package io.github.uuapi.sporteditor.core

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Plans realistic Health Connect step sessions for one day (pure Kotlin, unit tested).
 *
 * Health Connect readers (and audits) see how a total is split into time windows. A single
 * `00:00 -> now` record with 80 000 steps is an obvious anomaly, so the total is distributed
 * across several daytime walking/running sessions whose durations are plausible for the count
 * (roughly 95 steps per minute) and which never extend into the future.
 */
object HealthSessionPlanner {

    /** One planned `StepsRecord`: local epoch millis and step count. */
    data class Session(val startMillis: Long, val endMillis: Long, val count: Long)

    private const val START_MINUTE = 6 * 60 + 30   // earliest session 06:30
    private const val END_MINUTE = 22 * 60 + 20    // latest session ends 22:20
    private const val STEPS_PER_MINUTE = 95.0
    private const val MIN_SESSION_MINUTES = 6
    private const val MAX_SESSION_MINUTES = 70
    private const val MAX_SESSIONS = 16

    /**
     * @param totalSteps       steps to distribute (<= 0 returns an empty plan)
     * @param dayStartMillis   local midnight of the day (epoch millis)
     * @param nowMillis        current time (epoch millis); sessions never end after this
     */
    fun plan(totalSteps: Long, dayStartMillis: Long, nowMillis: Long): List<Session> {
        if (totalSteps <= 0L) return emptyList()
        val nowOffsetMin = ((nowMillis - dayStartMillis) / 60_000L).toInt().coerceAtLeast(0)
        val latestEnd = min(END_MINUTE, nowOffsetMin - 1)
        if (latestEnd <= 0) return singleFallback(totalSteps, dayStartMillis, nowMillis)

        if (latestEnd <= START_MINUTE + MIN_SESSION_MINUTES) {
            // Very early in the day: one short session that ends no later than now.
            val endMin = max(1, latestEnd)
            val startMin = max(0, endMin - MIN_SESSION_MINUTES)
            return listOf(
                Session(
                    startMillis = dayStartMillis + startMin * 60_000L,
                    endMillis = dayStartMillis + endMin * 60_000L,
                    count = totalSteps,
                ),
            )
        }

        val windowStart = START_MINUTE
        val windowMinutes = latestEnd - windowStart
        // Walking time needed for the total at ~95 steps/min, bounded by the available window.
        val activeMinutes = ceil(totalSteps / STEPS_PER_MINUTE).toInt()
            .coerceIn(MIN_SESSION_MINUTES, max(MIN_SESSION_MINUTES, (windowMinutes * 92) / 100))

        val sessionCount = ceil(activeMinutes.toDouble() / 25.0).toInt().coerceIn(1, MAX_SESSIONS)
        val durations = distribute(activeMinutes, sessionCount)
        // Spread sessions over the available window with even idle gaps.
        val totalGap = windowMinutes - activeMinutes
        val gapPerSide = if (sessionCount > 1) totalGap / (sessionCount - 1) else 0
        val leadingGap = if (sessionCount > 1) (totalGap - gapPerSide * (sessionCount - 1)) / 2 else totalGap / 2

        val raw = ArrayList<Pair<Int, Int>>(sessionCount)
        var cursor = windowStart + leadingGap
        for (i in 0 until sessionCount) {
            val duration = durations[i].coerceIn(1, windowMinutes)
            val startMin = cursor.coerceAtMost(latestEnd - 1)
            val endMin = min(latestEnd, startMin + duration)
            if (endMin > startMin) raw += startMin to endMin
            cursor = endMin + gapPerSide
        }
        if (raw.isEmpty()) return singleFallback(totalSteps, dayStartMillis, nowMillis)

        // Distribute the total proportional to duration; the last session takes the remainder.
        val totalDuration = raw.sumOf { (it.second - it.first).toDouble() }
        val counts = LongArray(raw.size)
        var assigned = 0L
        for (i in raw.indices) {
            if (i == raw.lastIndex) {
                counts[i] = totalSteps - assigned
            } else {
                val share = (totalSteps * ((raw[i].second - raw[i].first) / totalDuration)).toLong()
                counts[i] = share.coerceAtLeast(1L)
                assigned += counts[i]
            }
        }
        // Guard against over-assignment when every share was at least 1.
        var overflow = counts.sum() - totalSteps
        for (i in counts.indices.reversed()) {
            if (overflow <= 0L) break
            val reducible = min(overflow, counts[i] - 1L)
            if (reducible > 0L) {
                counts[i] -= reducible
                overflow -= reducible
            }
        }
        return raw.mapIndexed { i, (startMin, endMin) ->
            Session(
                startMillis = dayStartMillis + startMin * 60_000L,
                endMillis = dayStartMillis + endMin * 60_000L,
                count = counts[i],
            )
        }
    }

    private fun singleFallback(totalSteps: Long, dayStartMillis: Long, nowMillis: Long): List<Session> {
        // Just after midnight: one short session ending now (never in the future).
        val end = max(dayStartMillis + 1_000L, nowMillis)
        val start = max(dayStartMillis, end - MIN_SESSION_MINUTES * 60_000L)
        return listOf(Session(startMillis = start, endMillis = end, count = totalSteps))
    }

    /** Splits [total] into [parts] positive integers, keeping each within MAX_SESSION_MINUTES where possible. */
    private fun distribute(total: Int, parts: Int): List<Int> {
        if (parts <= 0) return emptyList()
        val base = total / parts
        val remainder = total % parts
        val result = IntArray(parts) { base + if (it < remainder) 1 else 0 }
        // Split any oversized chunk into smaller ones only when we still have spare parts.
        val capped = ArrayList<Int>(parts * 2)
        for (value in result) {
            var v = value
            while (v > MAX_SESSION_MINUTES && capped.size < MAX_SESSIONS - 1) {
                capped.add(MAX_SESSION_MINUTES)
                v -= MAX_SESSION_MINUTES
            }
            if (v > 0) capped.add(v)
        }
        // Re-normalise to the original total + part count semantics (sum unchanged).
        val diff = total - capped.sum()
        if (diff != 0 && capped.isNotEmpty()) {
            capped[capped.lastIndex] = max(1, capped.last() + diff)
        }
        return capped
    }
}
