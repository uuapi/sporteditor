package io.github.uuapi.sporteditor

import io.github.uuapi.sporteditor.core.HealthSessionPlanner
import io.github.uuapi.sporteditor.health.decodeHealthPlan
import io.github.uuapi.sporteditor.health.encodeHealthPlan
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HealthPlanCodecTest {

    private val day = LocalDate.of(2026, 12, 21)

    @Test
    fun planRoundTripsForTheSameDay() {
        val sessions = listOf(
            HealthSessionPlanner.Session(1_000L, 2_000L, 30L),
            HealthSessionPlanner.Session(3_000L, 4_000L, 70L),
        )
        val decoded = decodeHealthPlan(encodeHealthPlan(day, sessions), day)
        assertEquals(sessions, decoded)
    }

    @Test
    fun staleOrMalformedPlanIsIgnored() {
        val encoded = encodeHealthPlan(day, listOf(HealthSessionPlanner.Session(1L, 2L, 3L)))
        assertNull(decodeHealthPlan(encoded, day.plusDays(1)))
        assertNull(decodeHealthPlan("not json", day))
        assertNull(decodeHealthPlan("", day))
        assertNull(decodeHealthPlan(null, day))
    }
}
