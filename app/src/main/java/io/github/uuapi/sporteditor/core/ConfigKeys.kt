package io.github.uuapi.sporteditor.core

/**
 * Shared remote-preference key scheme. Both the manager app (writer) and the injected hooks
 * (reader) address the same flat namespace, so keys stay simple primitives:
 *
 * ```
 * default.m, default.max, default.auto, default.on, default.end
 * app.<package>.m, app.<package>.max, app.<package>.auto, app.<package>.on, app.<package>.end
 * ```
 */
object ConfigKeys {
    const val GROUP = "sporteditor"
    const val DEFAULT_PREFIX = "default."
    const val APP_PREFIX = "app."
    const val KEY_SYNC_STAMP = "pref_sync_time"

    fun prefixFor(pkg: String?): String =
        if (pkg.isNullOrEmpty()) DEFAULT_PREFIX else "$APP_PREFIX$pkg."

    fun m(prefix: String) = prefix + "m"
    fun max(prefix: String) = prefix + "max"
    fun auto(prefix: String) = prefix + "auto"
    fun on(prefix: String) = prefix + "on"
    fun end(prefix: String) = prefix + "end"
}
