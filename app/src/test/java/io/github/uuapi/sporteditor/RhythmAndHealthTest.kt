package io.github.uuapi.sporteditor

import io.github.uuapi.sporteditor.core.ActivityRhythm
import io.github.uuapi.sporteditor.core.HealthSessionPlanner
import io.github.uuapi.sporteditor.core.ImuSynth
import io.github.uuapi.sporteditor.core.StepConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityRhythmTest {

    @Test
    fun sleepingHoursNeverEmitSteps() {
        val day = 20_000L
        for (minute in 0 until 6 * 60 + 30) {
            val epochMinute = day * 1440 + minute
            assertEquals(0, ActivityRhythm.cadenceAt(epochMinute, minute, "pkg"))
        }
        for (minute in 23 * 60 + 30 until 1440) {
            val epochMinute = day * 1440 + minute
            assertEquals(0, ActivityRhythm.cadenceAt(epochMinute, minute, "pkg"))
        }
    }

    @Test
    fun dayContainsBurstsAndRestsWithinCadenceRange() {
        val day = 20_000L
        var active = 0
        val values = HashSet<Int>()
        for (minute in 0 until 1440) {
            val epochMinute = day * 1440 + minute
            val cadence = ActivityRhythm.cadenceAt(epochMinute, minute, "pkg")
            assertTrue(cadence in 0..104)
            if (cadence > 0) {
                active++
                values += cadence
                // Active minutes only occur inside the configured windows.
                assertFalse(ActivityRhythm.isSleeping(minute))
            }
        }
        assertTrue("expected active minutes across the day, got $active", active > 120)
        assertTrue("expected a resting portion inside active hours", active < 960)
        assertTrue("cadence should vary, got $values", values.size >= 8)
    }

    @Test
    fun cadenceStaysDeterministicAndRespectsCap() {
        val epochMinute = 20_000L * 1440 + 8 * 60 + 15
        val minute = 8 * 60 + 15
        val first = ActivityRhythm.cadenceAt(epochMinute, minute, "seed")
        val second = ActivityRhythm.cadenceAt(epochMinute, minute, "seed")
        assertEquals(first, second)
        for (m in 7 * 60 until 9 * 60) {
            val c = ActivityRhythm.cadenceAt(20_000L * 1440 + m, m, "seed", capCadence = 70)
            assertTrue("cap violated: $c", c in 0..70)
        }
    }

    @Test
    fun impliedSpeedUsesStrideModel() {
        assertEquals(0f, ActivityRhythm.impliedSpeedMps(0), 0.0001f)
        // 60 spm walking -> ~0.66..0.80 m stride -> ~0.72 m/s
        val walk = ActivityRhythm.impliedSpeedMps(60)
        assertTrue("walk=$walk", walk in 0.6f..0.85f)
        // 180 spm running -> ~1.1..1.34 m stride -> > 3 m/s
        val run = ActivityRhythm.impliedSpeedMps(180)
        assertTrue("run=$run", run in 3.0f..4.2f)
        // Monotonic in cadence.
        assertTrue(ActivityRhythm.impliedSpeedMps(90) > walk)
        assertTrue(run > ActivityRhythm.impliedSpeedMps(120))
    }
}

class ImuPressureTest {

    @Test
    fun pressureAndAltitudeAreStableAndFinite() {
        for (step in 0..60) {
            val t = step * 3_000_000_000L
            val alt = ImuSynth.altitude(t)
            val pressure = ImuSynth.pressure(t)
            assertTrue(alt.isFinite())
            assertTrue(pressure.isFinite())
            assertTrue(alt in 30f..60f)
            assertTrue(pressure in 990f..1030f)
        }
        assertTrue("pressure should vary slightly", ImuSynth.pressure(0) != ImuSynth.pressure(90_000_000_000L))
    }
}

class HealthSessionPlannerTest {

    private val dayStart = 20_000L * 86_400_000L

    @Test
    fun sessionsStayInsideTodayAndSumToTotal() {
        val now = dayStart + (22 * 60 + 0) * 60_000L
        for (total in longArrayOf(3000L, 12_000L, 80_000L)) {
            val sessions = HealthSessionPlanner.plan(total, dayStart, now)
            assertTrue("no sessions for $total", sessions.isNotEmpty())
            assertEquals("sum mismatch for $total", total, sessions.sumOf { it.count })
            assertTrue(sessions.all { it.startMillis >= dayStart })
            assertTrue(sessions.all { it.endMillis <= now })
            assertTrue(sessions.all { it.endMillis > it.startMillis })
            assertTrue(sessions.all { it.count > 0L })
            val sorted = sessions.sortedBy { it.startMillis }
            for (i in 1 until sorted.size) {
                assertTrue("overlap at $i", sorted[i].startMillis >= sorted[i - 1].endMillis)
            }
            for (s in sessions) {
                val minutes = (s.endMillis - s.startMillis) / 60_000.0
                val pace = s.count / minutes
                assertTrue("implausible pace $pace for $total", pace <= 200.0)
            }
        }
    }

    @Test
    fun sessionsNeverExtendIntoFutureAtMidday() {
        val now = dayStart + 12 * 3_600_000L
        val sessions = HealthSessionPlanner.plan(9_000L, dayStart, now)
        assertTrue(sessions.isNotEmpty())
        assertEquals(9_000L, sessions.sumOf { it.count })
        assertTrue(sessions.all { it.endMillis <= now })
        assertTrue(sessions.all { it.startMillis >= dayStart + (6 * 60 + 30) * 60_000L })
    }

    @Test
    fun justAfterMidnightStillProducesAValidShortSession() {
        val now = dayStart + 30_000L
        val sessions = HealthSessionPlanner.plan(500L, dayStart, now)
        assertEquals(1, sessions.size)
        assertEquals(500L, sessions[0].count)
        assertTrue(sessions[0].startMillis >= dayStart)
        assertTrue(sessions[0].endMillis <= now)
        assertTrue(sessions[0].endMillis > sessions[0].startMillis)
    }

    @Test
    fun zeroStepsProducesNoSessions() {
        val now = dayStart + 10 * 3_600_000L
        assertTrue(HealthSessionPlanner.plan(0L, dayStart, now).isEmpty())
        assertTrue(HealthSessionPlanner.plan(-10L, dayStart, now).isEmpty())
    }
}

class DefaultsTest {

    @Test
    fun stepEditingIsOffByDefault() {
        assertFalse(StepConfig().enabled)
        assertFalse(StepConfig.DEFAULT.enabled)
    }
}
