package io.github.uuapi.sporteditor

import io.github.uuapi.sporteditor.core.ConfigCodec
import io.github.uuapi.sporteditor.core.ConfigJson
import io.github.uuapi.sporteditor.core.ConfigKeys
import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepMode
import io.github.uuapi.sporteditor.target.TargetCatalog
import io.github.uuapi.sporteditor.ui.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

class SettingsRepositoryTest {

    private fun repo() = SettingsRepository(FakeSharedPreferences())

    @Test
    fun defaultsStartDisabledAndSaveNormalizesValues() {
        val repo = repo()
        assertFalse(repo.defaultConfig().enabled)

        repo.saveDefault(StepConfig(m = 999_999, endHour = 40, jitter = -3, dailyLimit = 5, mode = StepMode.ADD))
        val saved = repo.defaultConfig()
        assertEquals(StepConfig.MAX_M, saved.m)
        assertEquals(24, saved.endHour)
        assertEquals(0, saved.jitter)
        assertEquals(StepConfig.MIN_DAILY_LIMIT, saved.dailyLimit)
        assertFalse(saved.enabled)
    }

    @Test
    fun overridesShadowDefaultsAndClearRestoresThem() {
        val repo = repo()
        val pkg = "com.tencent.mm"
        repo.saveDefault(StepConfig(enabled = true, m = 100))
        assertFalse(repo.hasOverride(pkg))
        assertEquals(100, repo.configFor(pkg).m)
        assertEquals(0, repo.overrideCount())

        repo.saveConfigFor(pkg, StepConfig(enabled = true, m = 900, delivery = DeliveryMode.REPLACE))
        assertTrue(repo.hasOverride(pkg))
        assertEquals(900, repo.configFor(pkg).m)
        assertEquals(DeliveryMode.REPLACE, repo.configFor(pkg).delivery)
        assertEquals(1, repo.overrideCount())

        repo.clearOverride(pkg)
        assertFalse(repo.hasOverride(pkg))
        assertEquals(100, repo.configFor(pkg).m)
        assertEquals(0, repo.overrideCount())
    }

    @Test
    fun activeCountHonoursDefaultAndPerAppSwitches() {
        val repo = repo()
        assertEquals(0, repo.activeCount())

        repo.saveDefault(StepConfig(enabled = true))
        assertEquals(TargetCatalog.all.size, repo.activeCount())

        val disabled = "com.tencent.mm"
        repo.saveConfigFor(disabled, StepConfig(enabled = false))
        assertEquals(TargetCatalog.all.size - 1, repo.activeCount())
    }

    @Test
    fun exportImportRoundTripsAndClearsOldOverrides() {
        val repo = repo()
        repo.saveDefault(StepConfig(enabled = true, m = 150, mode = StepMode.AUTO))
        repo.saveConfigFor("com.tencent.mm", StepConfig(enabled = true, m = 500, mode = StepMode.ADD, dailyReset = true))
        val exported = repo.configJson()
        assertTrue(exported.contains("\"default\""))
        assertTrue(exported.contains("com.tencent.mm"))

        repo.saveDefault(StepConfig())
        repo.saveConfigFor("com.sina.weibo", StepConfig(m = 77))
        assertTrue(repo.hasOverride("com.sina.weibo"))

        assertTrue(repo.importConfigJson(exported))
        assertEquals(150, repo.defaultConfig().m)
        assertTrue(repo.defaultConfig().enabled)
        assertTrue(repo.hasOverride("com.tencent.mm"))
        assertEquals(500, repo.configFor("com.tencent.mm").m)
        assertFalse(repo.hasOverride("com.sina.weibo"))
    }

    @Test
    fun importRejectsInvalidDocumentsWithoutTouchingState() {
        val repo = repo()
        repo.saveDefault(StepConfig(m = 321))
        assertFalse(repo.importConfigJson("not json"))
        assertFalse(repo.importConfigJson("""{"apps":{}}"""))
        assertEquals(321, repo.defaultConfig().m)
    }

    @Test
    fun importIgnoresUnknownPackages() {
        val repo = repo()
        val json = ConfigJson.encodeDocument(
            StepConfig(m = 222),
            mapOf("com.unknown.app" to StepConfig(m = 333), "com.tencent.mm" to StepConfig(m = 444)),
        )
        assertTrue(repo.importConfigJson(json))
        assertFalse(repo.hasOverride("com.unknown.app"))
        assertTrue(repo.hasOverride("com.tencent.mm"))
        assertEquals(444, repo.configFor("com.tencent.mm").m)
        assertNotNull(repo.configJson())
    }
    @Test
    fun remoteReplayNeverOverwritesNewerEditsAndClearUpdatesStamp() = runBlocking {
        val local = FakeSharedPreferences()
        val remote = FakeSharedPreferences()
        val repo = SettingsRepository(local)
        repo.saveDefault(StepConfig(enabled = true, m = 111))
        repo.saveConfigFor("com.tencent.mm", StepConfig(enabled = true, m = 444))

        // Binding queues a full replay; an immediate edit must win after the queue drains.
        repo.bindRemote(remote)
        repo.saveDefault(StepConfig(enabled = true, m = 222))
        repo.awaitRemoteIdle()
        assertEquals(222, ConfigCodec.read(remote, ConfigKeys.DEFAULT_PREFIX).m)
        assertEquals(444, ConfigCodec.read(remote, ConfigKeys.prefixFor("com.tencent.mm")).m)

        repo.clearOverride("com.tencent.mm")
        repo.awaitRemoteIdle()
        assertFalse(remote.getInt(ConfigKeys.m(ConfigKeys.prefixFor("com.tencent.mm")), 0) != 0)
        assertTrue(remote.getLong(ConfigKeys.KEY_SYNC_STAMP, 0L) > 0L)
    }
}