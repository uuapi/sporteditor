package io.github.uuapi.sporteditor.core

import android.content.SharedPreferences

/**
 * Reads / writes [StepConfig] on any [SharedPreferences] using [ConfigKeys].
 * The same codec serves the app's local mirror and libxposed remote preferences.
 */
object ConfigCodec {

    fun read(prefs: SharedPreferences, prefix: String): StepConfig = StepConfig(
        m = prefs.safeInt(ConfigKeys.m(prefix), StepConfig.DEFAULT_M),
        max = prefs.safeInt(ConfigKeys.max(prefix), StepConfig.DEFAULT_MAX),
        auto = prefs.safeBoolean(ConfigKeys.auto(prefix), true),
        enabled = prefs.safeBoolean(ConfigKeys.on(prefix), true),
        endHour = prefs.safeInt(ConfigKeys.end(prefix), StepConfig.DEFAULT_END_HOUR),
    ).normalized()

    fun write(editor: SharedPreferences.Editor, prefix: String, config: StepConfig): SharedPreferences.Editor {
        val safe = config.normalized()
        return editor
            .putInt(ConfigKeys.m(prefix), safe.m)
            .putInt(ConfigKeys.max(prefix), safe.max)
            .putBoolean(ConfigKeys.auto(prefix), safe.auto)
            .putBoolean(ConfigKeys.on(prefix), safe.enabled)
            .putInt(ConfigKeys.end(prefix), safe.endHour)
    }

    /** Remote preferences may throw when the daemon is reconnecting; never let a read crash a hook. */
    private fun SharedPreferences.safeInt(key: String, def: Int): Int =
        runCatching { getInt(key, def) }.getOrDefault(def)

    private fun SharedPreferences.safeBoolean(key: String, def: Boolean): Boolean =
        runCatching { getBoolean(key, def) }.getOrDefault(def)
}
