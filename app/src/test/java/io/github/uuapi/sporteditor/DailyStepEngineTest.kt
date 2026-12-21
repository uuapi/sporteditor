package io.github.uuapi.sporteditor

import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.SimulateMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.core.StepMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyStepEngineTest {

    private fun cfg(
        m: Int = 10,
        max: Int = 1_000_000,
        mode: StepMode = StepMode.MULTIPLY,
        dailyLimit: Int = 100,
        jitter: Int = 0,
    ) = StepConfig(
        m = m,
        max = max,
        auto = mode == StepMode.AUTO,
        enabled = true,
        endHour = 23,
        mode = mode,
        delivery = DeliveryMode.REWRITE,
        dailyLimit = dailyLimit,
        jitter = jitter,
        cadence = 0,
        simulate = SimulateMode.OFF,
    )

    @Test
    fun multiplyModeGrowsWithRawDeltaAndStopsAtBudget() {
        val config = cfg(m = 10, dailyLimit = 150)
        val day = 20_000L

        var r = StepEngine.transformDaily(1000f, config, null, day, elapsedRealtime = 1_000, hour = 10)
        assertEquals(1000f, r.value, 0.001f) // baseline event

        r = StepEngine.transformDaily(1001f, config, r.state, day, elapsedRealtime = 2_000, hour = 10)
        assertEquals(1010f, r.value, 0.001f)

        r = StepEngine.transformDaily(1005f, config, r.state, day, elapsedRealtime = 3_000, hour = 10)
        assertEquals(1050f, r.value, 0.001f)

        r = StepEngine.transformDaily(1020f, config, r.state, day, elapsedRealtime = 4_000, hour = 10)
        assertEquals(1150f, r.value, 0.001f) // 20*10=200 > budget 150 -> capped at dayStart + 150

        r = StepEngine.transformDaily(1050f, config, r.state, day, elapsedRealtime = 5_000, hour = 10)
        assertEquals(1150f, r.value, 0.001f) // stays at budget
    }

    @Test
    fun dayRolloverKeepsReportedCounterContinuous() {
        val config = cfg(m = 10, dailyLimit = 100)
        val day1 = 20_000L
        val day2 = 20_001L

        var r = StepEngine.transformDaily(1000f, config, null, day1, 1_000, 10)
        r = StepEngine.transformDaily(1005f, config, r.state, day1, 2_000, 10)
        assertEquals(1050f, r.value, 0.001f)

        // First event of the new day: baseline moves to raw=2000, reported value is carried over.
        r = StepEngine.transformDaily(2000f, config, r.state, day2, 3_000, 10)
        assertEquals(1050f, r.value, 0.001f)
        assertEquals(day2, r.state.epochDay)
        assertEquals(1050f, r.state.dayStartReported, 0.001f)

        r = StepEngine.transformDaily(2001f, config, r.state, day2, 4_000, 10)
        assertEquals(1060f, r.value, 0.001f) // +10, not a jump backwards
    }

    @Test
    fun dailyResetRestartsReportedCounterOnNewDay() {
        val config = cfg(m = 10, dailyLimit = 100).copy(dailyReset = true)
        val day1 = 20_000L
        val day2 = 20_001L

        var r = StepEngine.transformDaily(1000f, config, null, day1, 1_000, 10)
        r = StepEngine.transformDaily(1005f, config, r.state, day1, 2_000, 10)
        assertEquals(1050f, r.value, 0.001f)

        // With dailyReset the new day restarts from 0 instead of carrying 1050.
        r = StepEngine.transformDaily(2000f, config, r.state, day2, 3_000, 10)
        assertEquals(0f, r.value, 0.001f)
        assertEquals(0f, r.state.dayStartReported, 0.001f)

        r = StepEngine.transformDaily(2001f, config, r.state, day2, 4_000, 10)
        assertEquals(10f, r.value, 0.001f)
    }

    @Test
    fun rebootRebasesBaselineWithoutDoubleCounting() {
        val config = cfg(m = 10, dailyLimit = 100)
        val day = 20_000L

        var r = StepEngine.transformDaily(1000f, config, null, day, elapsedRealtime = 100_000, hour = 10)
        r = StepEngine.transformDaily(1005f, config, r.state, day, elapsedRealtime = 101_000, hour = 10)
        assertEquals(1050f, r.value, 0.001f)

        // elapsedRealtime restarted (device rebooted) and the raw sensor now reads 20 000.
        r = StepEngine.transformDaily(20_000f, config, r.state, day, elapsedRealtime = 500, hour = 10)
        assertEquals(1050f, r.value, 0.001f)
        assertEquals(20_000f, r.state.baselineRaw, 0.001f)

        r = StepEngine.transformDaily(20_001f, config, r.state, day, elapsedRealtime = 1_500, hour = 10)
        assertEquals(1060f, r.value, 0.001f)
    }

    @Test
    fun loweringDailyLimitMidDayFreezesValueWithoutGoingBack() {
        val day = 20_000L
        var config = cfg(m = 1, mode = StepMode.ADD, dailyLimit = 200, jitter = 0)

        var r = StepEngine.transformDaily(1000f, config, null, day, 1_000, 10)
        r = StepEngine.transformDaily(1020f, config, r.state, day, 2_000, 10)
        r = StepEngine.transformDaily(1100f, config, r.state, day, 3_000, 10)
        val before = r.value // dayStart 1000 + delta 100 + m 1 = 1101
        assertEquals(1101f, before, 0.001f)

        config = config.copy(dailyLimit = 100) // ceiling drops from 1200 to 1100, below current 1101
        val frozen = StepEngine.transformDaily(1200f, config, r.state, day, 4_000, 10)
        assertEquals(before, frozen.value, 0.001f)
    }

    @Test
    fun autoModeWalksUpToBudget() {
        val config = cfg(m = 100, mode = StepMode.AUTO, dailyLimit = 250, jitter = 0)
        val day = 20_000L

        var r = StepEngine.transformDaily(1000f, config, null, day, 1_000, 10)
        // baseline 1000, dayStart 1000, ceiling 1250: first event -> 1100
        assertEquals(1100f, r.value, 0.001f)
        r = StepEngine.transformDaily(1000f, config, r.state, day, 2_000, 10)
        assertEquals(1200f, r.value, 0.001f)
        r = StepEngine.transformDaily(1000f, config, r.state, day, 3_000, 10)
        assertEquals(1250f, r.value, 0.001f)
        r = StepEngine.transformDaily(1000f, config, r.state, day, 4_000, 10)
        assertEquals(1250f, r.value, 0.001f)
    }

    @Test
    fun replaceModeReportsFixedValueWithinBudget() {
        val day = 20_000L
        val config = cfg(m = 9_999, mode = StepMode.REPLACE, dailyLimit = 20_000, jitter = 0)

        var r = StepEngine.transformDaily(0f, config, null, day, 1_000, 10)
        assertEquals(9_999f, r.value, 0.001f)
        r = StepEngine.transformDaily(5f, config, r.state, day, 2_000, 10)
        assertEquals(9_999f, r.value, 0.001f)

        val tooLarge = cfg(m = 50_000, mode = StepMode.REPLACE, dailyLimit = 20_000, jitter = 0)
        val capped = StepEngine.transformDaily(0f, tooLarge, null, day, 1_000, 10)
        assertEquals(20_000f, capped.value, 0.001f)
    }

    @Test
    fun replaceModeIgnoresHardwareCounterAboveFixedValue() {
        val day = 20_000L
        val config = cfg(m = 100, mode = StepMode.REPLACE, dailyLimit = 20_000, jitter = 0)

        // A real counter already at 5000 steps must not lift the fixed target above m.
        var r = StepEngine.transformDaily(5_000f, config, null, day, 1_000, 10)
        assertEquals(100f, r.value, 0.001f)
        r = StepEngine.transformDaily(5_001f, config, r.state, day, 2_000, 10)
        assertEquals(100f, r.value, 0.001f)
        r = StepEngine.transformDaily(5_500f, config, r.state, day, 3_000, 10)
        assertEquals(100f, r.value, 0.001f)
    }

    @Test
    fun replaceModeKeepsMonotonicWhenSwitchingFromHigherReportedValue() {
        val day = 20_000L
        val config = cfg(m = 100, mode = StepMode.REPLACE, dailyLimit = 20_000, jitter = 0)
        val previous = StepEngine.DailyStepState(
            epochDay = day,
            baselineRaw = 100f,
            lastRaw = 5_000f,
            dayStartReported = 0f,
            lastReported = 8_000f,
            dailyBudget = 20_000,
            autoCount = 0,
            elapsedRealtime = 1_000,
            rawDeltaOffset = 0f,
            initialized = true,
        )
        val r = StepEngine.transformDaily(5_001f, config, previous, day, 2_000, 10)
        assertEquals(8_000f, r.value, 0.001f)
    }

    @Test
    fun replaceModeIncrementalDetectorReportsFixedValue() {
        val config = cfg(m = 100, mode = StepMode.REPLACE, dailyLimit = 20_000, jitter = 0)
        val r = StepEngine.transformDaily(1f, config, null, 20_000L, 1_000, 10, incremental = true)
        assertEquals(100f, r.value, 0.001f)
    }

    @Test
    fun detectorModeIsIncremental() {
        val config = cfg(m = 3, dailyLimit = 100, jitter = 0)
        val day = 20_000L
        var r = StepEngine.transformDaily(1f, config, null, day, 1_000, 10, incremental = true)
        assertEquals(4f, r.value, 0.001f) // dayStart=1 + 1*3
        r = StepEngine.transformDaily(1f, config, r.state, day, 2_000, 10, incremental = true)
        assertEquals(7f, r.value, 0.001f)
        r = StepEngine.transformDaily(1f, config, r.state, day, 3_000, 10, incremental = true)
        assertEquals(10f, r.value, 0.001f)
    }

    @Test
    fun inactiveHoursPassThroughAndResetBaseline() {
        val config = cfg(m = 10, dailyLimit = 100)
        val r = StepEngine.transformDaily(1234f, config, null, 20_000L, 1_000, hour = 23)
        assertEquals(1234f, r.value, 0.001f)

        val disabled = StepEngine.transformDaily(500f, config.copy(enabled = false), r.state, 20_000L, 2_000, hour = 10)
        assertEquals(500f, disabled.value, 0.001f)
    }

    @Test
    fun jitterIsDeterministicAndBounded() {
        assertEquals(0, StepEngine.dailyJitter(0, 20_000L, "seed"))
        val a = StepEngine.dailyJitter(100, 20_000L, "seed")
        val b = StepEngine.dailyJitter(100, 20_000L, "seed")
        assertEquals(a, b)
        assertTrue(a in 0..100)
        val otherDay = StepEngine.dailyJitter(100, 20_001L, "seed")
        assertTrue(otherDay in 0..100)
        for (day in 20_000L..20_010L) {
            assertTrue(StepEngine.dailyJitter(100, day, "seed") in 0..100)
        }
    }

    @Test
    fun withModeKeepsLegacyAutoFlagInSync() {
        val auto = StepConfig().withMode(StepMode.MULTIPLY)
        assertEquals(StepMode.MULTIPLY, auto.mode)
        assertEquals(false, auto.auto)
        val back = auto.withMode(StepMode.AUTO)
        assertEquals(true, back.auto)
    }
}
