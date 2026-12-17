package io.github.uuapi.sporteditor

import io.github.uuapi.sporteditor.core.HandleTypeMap
import io.github.uuapi.sporteditor.core.ImuSynth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class HandleTypeMapTest {

    @Test
    fun storesAndReturnsHandleTypes() {
        val map = HandleTypeMap()
        map.put(5, 19)
        map.put(7, 18)
        assertEquals(19, map.get(5))
        assertEquals(18, map.get(7))
        assertNull(map.get(6))
        assertEquals(2, map.size())
    }

    @Test
    fun ignoresInvalidHandlesAndTypes() {
        val map = HandleTypeMap()
        map.put(-1, 19)
        map.put(1, 0)
        assertEquals(0, map.size())
        assertNull(map.get(1))
    }

    @Test
    fun snapshotIsDetachedAndRestorable() {
        val source = HandleTypeMap()
        source.put(3, 1)
        val snapshot = source.snapshot()
        source.clear()
        assertEquals(0, source.size())
        val restored = HandleTypeMap()
        snapshot.forEach { (h, t) -> restored.put(h, t) }
        assertEquals(1, restored.get(3))
    }
}

class ImuSynthTest {

    @Test
    fun accelAndGyroAreFiniteThreeAxisSamples() {
        for (tick in 0..20) {
            val t = tick * 100_000_000L
            val accel = ImuSynth.accel(t, 120)
            val gyro = ImuSynth.gyro(t, 120)
            assertEquals(3, accel.size)
            assertEquals(3, gyro.size)
            assertTrue(accel.all { it.isFinite() })
            assertTrue(gyro.all { it.isFinite() })
            // Gravity stays on the Z axis with a small oscillation.
            assertTrue(abs(accel[2]) in 8f..12f)
        }
    }

    @Test
    fun rotationVectorIsNormalizedQuaternion() {
        for (tick in 0..20) {
            val vec = ImuSynth.rotationVector(tick * 50_000_000L, 90)
            assertEquals(4, vec.size)
            val norm = kotlin.math.sqrt(vec.sumOf { (it * it).toDouble() })
            assertTrue("norm=$norm", abs(norm - 1.0) < 1e-4)
        }
    }

    @Test
    fun cadenceHzClampsToSupportedRange() {
        assertEquals(1f, ImuSynth.cadenceHz(60), 0.0001f)
        assertEquals(1f, ImuSynth.cadenceHz(0), 0.0001f) // 0 -> default 60 spm
        assertEquals(4f, ImuSynth.cadenceHz(240), 0.0001f)
        assertEquals(4f, ImuSynth.cadenceHz(999), 0.0001f)
        assertNotNull(ImuSynth.accel(0L, 60))
    }
}
