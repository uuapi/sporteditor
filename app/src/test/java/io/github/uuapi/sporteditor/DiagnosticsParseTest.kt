package io.github.uuapi.sporteditor

import io.github.uuapi.sporteditor.module.Diagnostics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsParseTest {

    @Test
    fun parsesPerTypeReportedValuesAndDays() {
        val xml = """
            @@com.tencent.mm
            <?xml version='1.0' encoding='utf-8' standalone='yes' ?>
            <map>
                <int name="com.tencent.mm.0.lastReported" value="1234" />
                <float name="com.tencent.mm.0.day" value="20000" />
                <float name="com.tencent.mm.-2.lastReported" value="42.5" />
                <int name="com.tencent.mm.-1.day" value="20003" />
                <string name="pref_sync_time" value="ignored" />
            </map>
            @@com.eg.android.AlipayGphone
            <map>
                <float name="com.eg.android.AlipayGphone.0.lastReported" value="88.5" />
            </map>
        """.trimIndent()

        val states = Diagnostics.parseStates(xml)
        assertEquals(2, states.size)
        val wechat = states[0]
        assertEquals("com.tencent.mm", wechat.packageName)
        assertEquals(1234f, wechat.lastReported.getValue(0))
        assertEquals(42.5f, wechat.lastReported.getValue(-2))
        assertEquals(20_000L, wechat.days.getValue(0))
        assertEquals(20_003L, wechat.days.getValue(-1))
        val alipay = states[1]
        assertEquals("com.eg.android.AlipayGphone", alipay.packageName)
        assertEquals(88.5f, alipay.lastReported.getValue(0))
        assertTrue(alipay.days.isEmpty())
    }

    @Test
    fun ignoresLinesWithoutPackageOrValue() {
        val xml = """
            <map>
                <float name="0.lastReported" value="9.0" />
            </map>
            @@com.sina.weibo
            <map>
                <float name="com.sina.weibo.0.lastReported" value="bad" />
                <boolean name="com.sina.weibo.0.day" value="true" />
            </map>
        """.trimIndent()
        val states = Diagnostics.parseStates(xml)
        assertEquals(1, states.size)
        assertEquals("com.sina.weibo", states[0].packageName)
        assertTrue(states[0].lastReported.isEmpty())
        assertTrue(states[0].days.isEmpty())
    }
}
