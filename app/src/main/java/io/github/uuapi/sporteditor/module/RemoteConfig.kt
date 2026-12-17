package io.github.uuapi.sporteditor.module

import android.content.SharedPreferences
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.ConfigCodec
import io.github.uuapi.sporteditor.core.ConfigKeys
import io.github.uuapi.sporteditor.core.StepConfig

/**
 * Hook-side view of the remote preferences written by the manager app.
 * Every lookup is fail-open: a missing key, a reconnecting daemon or a malformed value
 * falls back to defaults instead of throwing inside a hooked framework method.
 */
object RemoteConfig {

    @Volatile
    private var prefs: SharedPreferences? = null

    fun bind(module: XposedModule) {
        prefs = runCatching { module.getRemotePreferences(ConfigKeys.GROUP) }.getOrNull()
    }

    fun default(): StepConfig {
        val p = prefs ?: return StepConfig.DEFAULT
        return runCatching { ConfigCodec.read(p, ConfigKeys.DEFAULT_PREFIX) }.getOrDefault(StepConfig.DEFAULT)
    }

    /** Per-app override when present, otherwise the global default. */
    fun forPackage(packageName: String): StepConfig {
        val p = prefs ?: return StepConfig.DEFAULT
        return runCatching {
            val prefix = ConfigKeys.prefixFor(packageName)
            val hasOverride = p.getInt(ConfigKeys.m(prefix), 0) != 0
            if (hasOverride) ConfigCodec.read(p, prefix) else ConfigCodec.read(p, ConfigKeys.DEFAULT_PREFIX)
        }.getOrDefault(StepConfig.DEFAULT)
    }
}
