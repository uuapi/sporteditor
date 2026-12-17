package io.github.uuapi.sporteditor

import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StepEngineTest {

    private val config = StepConfig(m = 100, max = 1000, auto = true, enabled = true, endHour = 23)

    @Test
    fun autoModeWalksTheLadder() {
        // event 1: value + m*0, event 2: value + m*1, event 3: value + m*2 ...
        val first = StepEngine.nextStep(500f, config, counter = 0, hour = 10)
        assertEquals(500f, first.value, 0.001f)
        assertEquals(1, first.counter)

        val second = StepEngine.nextStep(500f, config, counter = first.counter, hour = 10)
        assertEquals(600f, second.value, 0.001f)
        assertEquals(2, second.counter)

        val third = StepEngine.nextStep(500f, config, counter = second.counter, hour = 10)
        assertEquals(700f, third.value, 0.001f)
        assertEquals(3, third.counter)
    }

    @Test
    fun autoModeResetsWhenLadderExceedsMax() {
        // 500 + 100*6 = 1100 > 1000 -> keep value, reset ladder
        val result = StepEngine.nextStep(500f, config, counter = 6, hour = 10)
        assertEquals(500f, result.value, 0.001f)
        assertEquals(0, result.counter)
    }

    @Test
    fun ratioModeMultipliesUntilMax() {
        val ratio = config.copy(m = 3, auto = false)
        val within = StepEngine.nextStep(300f, ratio, counter = 0, hour = 10)
        assertEquals(900f, within.value, 0.001f)

        val beyond = StepEngine.nextStep(400f, ratio, counter = 0, hour = 10)
        assertEquals(400f, beyond.value, 0.001f)
        assertEquals(0, beyond.counter)
    }

    @Test
    fun editingStopsAtEndHourAndWhenDisabled() {
        assertTrue(StepEngine.isActive(config, hour = 22))
        assertFalse(StepEngine.isActive(config, hour = 23))
        assertFalse(StepEngine.isActive(config, hour = 23 + 1))

        val disabled = config.copy(enabled = false)
        assertFalse(StepEngine.isActive(disabled, hour = 10))
        val untouched = StepEngine.nextStep(1234f, disabled, counter = 3, hour = 10)
        assertEquals(1234f, untouched.value, 0.001f)
        assertEquals(3, untouched.counter)
    }

    @Test
    fun endHourOf24AllowsTheWholeDay() {
        val allDay = config.copy(endHour = 24)
        assertTrue(StepEngine.isActive(allDay, hour = 23))
    }

    @Test
    fun invalidMultiplierIsIgnored() {
        val invalid = config.copy(m = 0)
        assertFalse(StepEngine.isActive(invalid, hour = 10))
    }

    @Test
    fun configNormalizationClampsOutOfRangeValues() {
        val wild = StepConfig(m = 0, max = 99, endHour = 42).normalized()
        assertEquals(StepConfig.MIN_M, wild.m)
        assertEquals(StepConfig.MIN_MAX, wild.max)
        assertEquals(24, wild.endHour)

        val huge = StepConfig(m = 99_999, max = 99_999_999, endHour = -5).normalized()
        assertEquals(StepConfig.MAX_M, huge.m)
        assertEquals(StepConfig.MAX_MAX, huge.max)
        assertEquals(0, huge.endHour)
    }

    @Test
    fun accelTransformCyclesEveryThreeTicks() {
        val values = floatArrayOf(2f, 10f, 5f)
        StepEngine.applyAccel(values, tick = 1) // else branch: *10, y-15, z+20
        assertArrayEquals(floatArrayOf(20f, -5f, 25f), values, 0.001f)

        val values2 = floatArrayOf(2f, 10f, 5f)
        StepEngine.applyAccel(values2, tick = 2) // %2==0: *1000, y-5, z-20
        assertArrayEquals(floatArrayOf(2000f, 5f, -15f), values2, 0.001f)

        val values3 = floatArrayOf(2f, 10f, 5f)
        StepEngine.applyAccel(values3, tick = 3) // %3==0: *100, y-10
        assertArrayEquals(floatArrayOf(200f, 0f, 5f), values3, 0.001f)
    }

    @Test
    fun shortAccelArrayIsLeftUntouched() {
        val values = floatArrayOf(1f, 2f)
        StepEngine.applyAccel(values, tick = 2)
        assertArrayEquals(floatArrayOf(1f, 2f), values, 0.001f)
    }
}
