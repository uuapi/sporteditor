package io.github.uuapi.sporteditor.core

/**
 * Shared remote-preference key scheme. Both the manager app (writer) and the injected hooks
 * (reader) address the same flat namespace:
 *
 * ```
 * default.m, default.max, default.auto, default.on, default.end
 * default.mode, default.delivery, default.dailyLimit, default.jitter, default.cadence, default.simulate
 * app.<package>.<field>
 * ```
 */
object ConfigKeys {
    const val GROUP = "sporteditor"
    const val DEFAULT_PREFIX = "default."
    const val APP_PREFIX = "app."
    const val KEY_SYNC_STAMP = "pref_sync_time"

    /** Optional JSON file channel shared with hooked processes (T8). */
    const val TMP_CONFIG_PATH = "/data/local/tmp/sporteditor_config.json"

    fun prefixFor(pkg: String?): String =
        if (pkg.isNullOrEmpty()) DEFAULT_PREFIX else "$APP_PREFIX$pkg."

    fun m(prefix: String) = prefix + "m"
    fun max(prefix: String) = prefix + "max"
    fun auto(prefix: String) = prefix + "auto"
    fun on(prefix: String) = prefix + "on"
    fun end(prefix: String) = prefix + "end"
    fun mode(prefix: String) = prefix + "mode"
    fun delivery(prefix: String) = prefix + "delivery"
    fun dailyLimit(prefix: String) = prefix + "dailyLimit"
    fun jitter(prefix: String) = prefix + "jitter"
    fun cadence(prefix: String) = prefix + "cadence"
    fun simulate(prefix: String) = prefix + "simulate"
}
