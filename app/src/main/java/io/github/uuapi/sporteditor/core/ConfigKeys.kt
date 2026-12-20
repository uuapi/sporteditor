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

    /**
     * Settings.Secure key carrying the JSON config document (T8 replacement for the old
     * /data/local/tmp file, which untrusted_app processes cannot read under SELinux).
     * Written by the manager app through root `settings put secure ...`; readable by any app
     * through ContentResolver without permissions; cached with a 1 second TTL on the hook side.
     */
    const val SECURE_CONFIG_KEY = "sporteditor_config"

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
    fun dailyReset(prefix: String) = prefix + "dailyReset"
}
