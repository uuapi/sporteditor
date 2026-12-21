package io.github.uuapi.sporteditor.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.libxposed.service.XposedService
import io.github.uuapi.sporteditor.core.ConfigCodec
import io.github.uuapi.sporteditor.core.ConfigJson
import io.github.uuapi.sporteditor.core.ConfigKeys
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.target.TargetCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Single source of truth for step-editing settings.
 *
 * The app's private [SharedPreferences] is authoritative so the UI survives process death and
 * reboots; every write is mirrored into libxposed remote preferences (group "sporteditor")
 * when the LSPosed service is bound. When the service connects, [pushAll] replays the whole
 * local state into the daemon on a background thread, which covers the case where remote
 * preferences were reset without blocking the main thread during service binding.
 */
class SettingsRepository internal constructor(
    private val local: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(LOCAL_PREFS, Context.MODE_PRIVATE),
    )

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var remote: SharedPreferences? = null

    @Volatile
    var serviceBound: Boolean = false
        private set

    fun attachService(service: XposedService?) {
        if (service == null) {
            remote = null
            serviceBound = false
            return
        }
        val prefs = runCatching { service.getRemotePreferences(ConfigKeys.GROUP) }.getOrNull()
        remote = prefs
        serviceBound = prefs != null
        if (prefs != null) {
            val snapshot = localSnapshot()
            ioScope.launch { runCatching { pushSnapshot(prefs, snapshot) } }
        }
    }

    private class LocalSnapshot(
        val default: StepConfig,
        val overrides: Map<String, StepConfig>,
    )

    private fun localSnapshot(): LocalSnapshot {
        val default = defaultConfig()
        val overrides = LinkedHashMap<String, StepConfig>()
        for (target in TargetCatalog.all) {
            if (hasOverride(target.packageName)) overrides[target.packageName] = configFor(target.packageName)
        }
        return LocalSnapshot(default, overrides)
    }

    private fun pushSnapshot(prefs: SharedPreferences, snapshot: LocalSnapshot) {
        prefs.edit {
            ConfigCodec.write(this, ConfigKeys.DEFAULT_PREFIX, snapshot.default)
            for ((pkg, cfg) in snapshot.overrides) {
                ConfigCodec.write(this, ConfigKeys.prefixFor(pkg), cfg)
            }
            putLong(ConfigKeys.KEY_SYNC_STAMP, System.currentTimeMillis())
        }
    }

    // ---------- defaults ----------

    fun defaultConfig(): StepConfig = ConfigCodec.read(local, ConfigKeys.DEFAULT_PREFIX)

    fun saveDefault(config: StepConfig) {
        val safe = config.normalized()
        local.edit { ConfigCodec.write(this, ConfigKeys.DEFAULT_PREFIX, safe) }
        writeRemote(ConfigKeys.DEFAULT_PREFIX, safe)
    }

    // ---------- per-app overrides ----------

    fun hasOverride(packageName: String): Boolean =
        local.getInt(ConfigKeys.m(ConfigKeys.prefixFor(packageName)), 0) != 0

    fun configFor(packageName: String): StepConfig {
        val prefix = ConfigKeys.prefixFor(packageName)
        return if (hasOverride(packageName)) ConfigCodec.read(local, prefix) else defaultConfig()
    }

    fun saveConfigFor(packageName: String, config: StepConfig) {
        val prefix = ConfigKeys.prefixFor(packageName)
        val safe = config.normalized()
        local.edit { ConfigCodec.write(this, prefix, safe) }
        writeRemote(prefix, safe)
    }

    fun clearOverride(packageName: String) {
        val prefix = ConfigKeys.prefixFor(packageName)
        local.edit { ConfigCodec.remove(this, prefix) }
        val prefs = remote ?: return
        runCatching {
            prefs.edit {
                ConfigCodec.remove(this, prefix)
                putLong(ConfigKeys.KEY_SYNC_STAMP, System.currentTimeMillis())
            }
        }
    }

    /** Number of targets with an explicit override; used by the overview tiles. */
    fun overrideCount(): Int = TargetCatalog.all.count { hasOverride(it.packageName) }

    /** Number of targets that would be edited right now under current settings. */
    fun activeCount(): Int {
        val default = defaultConfig()
        return TargetCatalog.all.count { target ->
            val config = if (hasOverride(target.packageName)) configFor(target.packageName) else default
            config.enabled && config.m >= StepConfig.MIN_M
        }
    }

    /**
     * Serialises the whole local state (defaults + per-app overrides) as the JSON document
     * accepted by the `Settings.Secure` channel (`sporteditor_config`).
     */
    fun configJson(): String {
        val apps = LinkedHashMap<String, StepConfig>()
        for (target in TargetCatalog.all) {
            if (hasOverride(target.packageName)) apps[target.packageName] = configFor(target.packageName)
        }
        return ConfigJson.encodeDocument(defaultConfig(), apps)
    }

    /**
     * Replaces the whole local configuration from a JSON document (the same shape exported by
     * [configJson]). Unknown packages are ignored; existing per-app overrides not present in the
     * document are cleared. Returns false when the document cannot be parsed or lacks `default`.
     */
    fun importConfigJson(json: String): Boolean {
        val doc = ConfigJson.parseDocument(json) ?: return false
        val defaultCfg = doc.default ?: return false
        val apps = doc.apps.filterKeys { TargetCatalog.contains(it) }

        fun writeAll(editor: SharedPreferences.Editor) {
            ConfigCodec.write(editor, ConfigKeys.DEFAULT_PREFIX, defaultCfg)
            for (target in TargetCatalog.all) ConfigCodec.remove(editor, ConfigKeys.prefixFor(target.packageName))
            for ((pkg, cfg) in apps) ConfigCodec.write(editor, ConfigKeys.prefixFor(pkg), cfg)
        }

        local.edit { writeAll(this) }
        val remotePrefs = remote
        if (remotePrefs != null) {
            runCatching {
                remotePrefs.edit {
                    writeAll(this)
                    putLong(ConfigKeys.KEY_SYNC_STAMP, System.currentTimeMillis())
                }
            }
        }
        return true
    }

    /** Replays every local setting into remote preferences when the service (re)connects. */
    fun pushAll() {
        val prefs = remote ?: return
        runCatching { pushSnapshot(prefs, localSnapshot()) }
    }

    private fun writeRemote(prefix: String, config: StepConfig) {
        val prefs = remote ?: return
        runCatching {
            prefs.edit {
                ConfigCodec.write(this, prefix, config)
                putLong(ConfigKeys.KEY_SYNC_STAMP, System.currentTimeMillis())
            }
        }
    }

    companion object {
        const val LOCAL_PREFS = "sporteditor_local"
    }
}
