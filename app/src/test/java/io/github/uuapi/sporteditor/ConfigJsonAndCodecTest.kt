package io.github.uuapi.sporteditor

import io.github.uuapi.sporteditor.core.ConfigCodec
import io.github.uuapi.sporteditor.core.ConfigJson
import io.github.uuapi.sporteditor.core.ConfigKeys
import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.SimulateMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepMode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigJsonAndCodecTest {

    private val custom = StepConfig(
        m = 250,
        max = 50_000,
        auto = false,
        enabled = true,
        endHour = 21,
        mode = StepMode.ADD,
        delivery = DeliveryMode.REPLACE,
        dailyLimit = 12_000,
        jitter = 300,
        cadence = 90,
        simulate = SimulateMode.FULL,
        dailyReset = true,
    )

    @Test
    fun jsonDocumentRoundTripsDefaultsAndApps() {
        val json = ConfigJson.encodeDocument(custom, mapOf("com.tencent.mm" to custom.copy(m = 777)))
        val doc = ConfigJson.parseDocument(json)
        assertNotNull(doc)
        assertEquals(custom.normalized(), doc!!.default)
        assertEquals(777, doc.apps.getValue("com.tencent.mm").m)
        assertEquals(DeliveryMode.REPLACE, doc.apps.getValue("com.tencent.mm").delivery)
    }

    @Test
    fun jsonDocumentToleratesPartialAndInvalidInput() {
        val partial = ConfigJson.parseDocument("""{"default":{"m":300}}""")
        assertNotNull(partial)
        assertEquals(300, partial!!.default!!.m)
        assertTrue(partial.apps.isEmpty())
        assertNull(ConfigJson.parseDocument("not json"))
        assertNull(ConfigJson.parseDocument("{bad"))
        val missingDefault = ConfigJson.parseDocument("""{"apps":{"com.tencent.mm":{"m":9}}}""")
        assertNotNull(missingDefault)
        assertNull(missingDefault!!.default)
    }

    @Test
    fun jsonParseDefaultsLegacyAutoFlagAndNormalizes() {
        val obj = JSONObject("""{"m":999999,"max":50000,"auto":false,"end":30,"jitter":-5}""")
        val parsed = ConfigJson.parse(obj)
        assertEquals(StepMode.MULTIPLY, parsed.mode)
        assertEquals(StepConfig.MAX_M, parsed.m)
        assertEquals(24, parsed.endHour)
        assertEquals(0, parsed.jitter)
        assertFalse(parsed.enabled)
        assertEquals(DeliveryMode.REWRITE, parsed.delivery)
        assertEquals(SimulateMode.OFF, parsed.simulate)
    }

    @Test
    fun codecRoundTripsThroughSharedPreferences() {
        val prefs = FakeSharedPreferences()
        val editor = ConfigCodec.write(prefs.edit(), ConfigKeys.DEFAULT_PREFIX, custom)
        editor.apply()
        assertEquals(custom.normalized(), ConfigCodec.read(prefs, ConfigKeys.DEFAULT_PREFIX))
    }

    @Test
    fun codecDefaultsToLegacyFieldsWhenEmpty() {
        val prefs = FakeSharedPreferences()
        val empty = ConfigCodec.read(prefs, ConfigKeys.DEFAULT_PREFIX)
        assertFalse(empty.enabled)
        assertEquals(StepMode.AUTO, empty.mode)
        assertEquals(StepConfig.DEFAULT_M, empty.m)
        assertEquals(StepConfig.DEFAULT_MAX, empty.dailyLimit)

        prefs.edit().putBoolean(ConfigKeys.auto(ConfigKeys.DEFAULT_PREFIX), false).apply()
        assertEquals(StepMode.MULTIPLY, ConfigCodec.read(prefs, ConfigKeys.DEFAULT_PREFIX).mode)
    }

    @Test
    fun codecRemoveClearsEveryFieldOfThePrefix() {
        val prefs = FakeSharedPreferences()
        ConfigCodec.write(prefs.edit(), "app.com.tencent.mm.", custom).apply()
        assertTrue(prefs.raw().isNotEmpty())
        ConfigCodec.remove(prefs.edit(), "app.com.tencent.mm.").apply()
        assertTrue(prefs.raw().isEmpty())
    }
}
