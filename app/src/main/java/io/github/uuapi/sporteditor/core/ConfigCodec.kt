package io.github.uuapi.sporteditor.core

import android.content.SharedPreferences

/**
 * Reads / writes [StepConfig] on any [SharedPreferences] using [ConfigKeys].
 * The same codec serves the app's local mirror and libxposed remote preferences.
 */
object ConfigCodec {

    val ALL_FIELDS: List<(String) -> String> = listOf(
        ConfigKeys::m, ConfigKeys::max, ConfigKeys::auto, ConfigKeys::on, ConfigKeys::end,
        ConfigKeys::mode, ConfigKeys::delivery, ConfigKeys::dailyLimit,
        ConfigKeys::jitter, ConfigKeys::cadence, ConfigKeys::simulate, ConfigKeys::dailyReset,
    )

    fun read(prefs: SharedPreferences, prefix: String): StepConfig {
        val m = prefs.safeInt(ConfigKeys.m(prefix), StepConfig.DEFAULT_M)
        val max = prefs.safeInt(ConfigKeys.max(prefix), StepConfig.DEFAULT_MAX)
        val auto = prefs.safeBoolean(ConfigKeys.auto(prefix), true)
        val enabled = prefs.safeBoolean(ConfigKeys.on(prefix), false)
        val end = prefs.safeInt(ConfigKeys.end(prefix), StepConfig.DEFAULT_END_HOUR)
        val mode = StepMode.from(prefs.safeString(ConfigKeys.mode(prefix), null))
            ?: if (auto) StepMode.AUTO else StepMode.MULTIPLY
        return StepConfig(
            m = m,
            max = max,
            auto = auto,
            enabled = enabled,
            endHour = end,
            mode = mode,
            delivery = DeliveryMode.from(prefs.safeString(ConfigKeys.delivery(prefix), null)) ?: DeliveryMode.REWRITE,
            dailyLimit = prefs.safeInt(ConfigKeys.dailyLimit(prefix), max),
            jitter = prefs.safeInt(ConfigKeys.jitter(prefix), StepConfig.DEFAULT_JITTER),
            cadence = prefs.safeInt(ConfigKeys.cadence(prefix), 0),
            simulate = SimulateMode.from(prefs.safeString(ConfigKeys.simulate(prefix), null)) ?: SimulateMode.OFF,
            dailyReset = prefs.safeBoolean(ConfigKeys.dailyReset(prefix), false),
        ).normalized()
    }

    fun write(editor: SharedPreferences.Editor, prefix: String, config: StepConfig): SharedPreferences.Editor {
        val safe = config.normalized()
        return editor
            .putInt(ConfigKeys.m(prefix), safe.m)
            .putInt(ConfigKeys.max(prefix), safe.max)
            .putBoolean(ConfigKeys.auto(prefix), safe.mode == StepMode.AUTO)
            .putBoolean(ConfigKeys.on(prefix), safe.enabled)
            .putInt(ConfigKeys.end(prefix), safe.endHour)
            .putString(ConfigKeys.mode(prefix), safe.mode.key)
            .putString(ConfigKeys.delivery(prefix), safe.delivery.key)
            .putInt(ConfigKeys.dailyLimit(prefix), safe.dailyLimit)
            .putInt(ConfigKeys.jitter(prefix), safe.jitter)
            .putInt(ConfigKeys.cadence(prefix), safe.cadence)
            .putString(ConfigKeys.simulate(prefix), safe.simulate.key)
            .putBoolean(ConfigKeys.dailyReset(prefix), safe.dailyReset)
    }

    /** Removes every field of one prefix (used when clearing a per-app override). */
    fun remove(editor: SharedPreferences.Editor, prefix: String): SharedPreferences.Editor {
        for (field in ALL_FIELDS) editor.remove(field(prefix))
        return editor
    }

    /** Remote preferences may throw when the daemon is reconnecting; never let a read crash a hook. */
    private fun SharedPreferences.safeInt(key: String, def: Int): Int =
        runCatching { getInt(key, def) }.getOrDefault(def)

    private fun SharedPreferences.safeBoolean(key: String, def: Boolean): Boolean =
        runCatching { getBoolean(key, def) }.getOrDefault(def)

    private fun SharedPreferences.safeString(key: String, def: String?): String? =
        runCatching { getString(key, def) }.getOrNull()
}
