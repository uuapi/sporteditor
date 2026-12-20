package io.github.uuapi.sporteditor

import io.github.uuapi.sporteditor.target.HookStrategy
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.target.TargetSpecial
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetCatalogTest {

    @Test
    fun catalogMatchesTheDeclaredScopeCount() {
        assertEquals(31, TargetCatalog.all.size)
        assertEquals(31, TargetCatalog.all.map { it.packageName }.toSet().size)
        assertTrue(TargetCatalog.all.all { it.label.isNotBlank() })
    }

    @Test
    fun everyScopePackageIsDeclaredInResourcesAndXposedScope() {
        val manifestFile = java.io.File("src/main/resources/META-INF/xposed/scope.list")
        val arrayFile = java.io.File("src/main/res/values/arrays.xml")
        assertTrue("scope.list missing", manifestFile.exists())
        assertTrue("arrays.xml missing", arrayFile.exists())

        val scopeLines = manifestFile.readLines().map { it.trim() }.filter { it.isNotEmpty() }
        assertEquals(TargetCatalog.all.map { it.packageName }, scopeLines)

        val arrayText = arrayFile.readText()
        for (target in TargetCatalog.all) {
            assertTrue("arrays.xml misses ${target.packageName}", arrayText.contains("<item>${target.packageName}</item>"))
        }
    }

    @Test
    fun lookupsReturnCatalogEntries() {
        val wechat = TargetCatalog.find("com.tencent.mm")
        assertNotNull(wechat)
        assertEquals(HookStrategy.WECHAT, wechat!!.strategy)

        val alipay = TargetCatalog.find("com.eg.android.AlipayGphone")
        assertNotNull(alipay)
        assertEquals(HookStrategy.ALIPAY, alipay!!.strategy)

        assertNull(TargetCatalog.find("com.example.unknown"))
        assertFalse(TargetCatalog.contains("com.example.unknown"))
    }

    @Test
    fun allStrategiesAreRepresented() {
        val grouped = TargetCatalog.grouped()
        assertEquals(
            setOf(HookStrategy.SENSOR, HookStrategy.SENSOR_LISTENER, HookStrategy.WECHAT, HookStrategy.ALIPAY),
            grouped.keys,
        )
        assertEquals(1, grouped.getValue(HookStrategy.WECHAT).size)
        assertEquals(1, grouped.getValue(HookStrategy.ALIPAY).size)
    }

    @Test
    fun specialHooksAreMappedToTheExpectedTargets() {
        assertEquals(TargetSpecial.WECHAT_GETTER, TargetCatalog.find("com.tencent.mm")!!.special)
        assertEquals(TargetSpecial.HUAWEI_MODEL, TargetCatalog.find("com.huawei.health")!!.special)
        assertEquals(TargetSpecial.YUEDONG, TargetCatalog.find("com.yuedong.sport")!!.special)
        assertEquals(TargetSpecial.OPPO_ENGINE, TargetCatalog.find("com.heytap.health")!!.special)
        assertEquals(TargetSpecial.NONE, TargetCatalog.find("com.tencent.mobileqq")!!.special)
        assertEquals(4, TargetCatalog.all.count { it.special != TargetSpecial.NONE })
    }

    @Test
    fun strategyMappingFollowsTheOriginalModule() {
        assertEquals(HookStrategy.SENSOR_LISTENER, TargetCatalog.find("com.tencent.mobileqq")!!.strategy)
        assertEquals(HookStrategy.SENSOR_LISTENER, TargetCatalog.find("com.heytap.health")!!.strategy)
        assertEquals(HookStrategy.SENSOR_LISTENER, TargetCatalog.find("com.alibaba.android.rimet")!!.strategy)
        assertEquals(HookStrategy.SENSOR, TargetCatalog.find("com.huawei.health")!!.strategy)
        assertEquals(HookStrategy.SENSOR, TargetCatalog.find("com.taobao.taobao")!!.strategy)
        assertEquals(HookStrategy.SENSOR, TargetCatalog.find("com.sina.weibo")!!.strategy)
        assertEquals(HookStrategy.SENSOR, TargetCatalog.find("com.zjwh.android_wh_physicalfitness")!!.strategy)
        assertEquals(HookStrategy.SENSOR, TargetCatalog.find("com.bxkj.student")!!.strategy)
        assertEquals(TargetSpecial.NONE, TargetCatalog.find("com.bxkj.student")!!.special)
    }
}
