package io.github.uuapi.sporteditor.module

import android.util.Log
import io.github.libxposed.api.XposedModule

/** Dual-channel log: logcat (`adb logcat -s SportEditor`) plus libxposed / LSPosed log. */
object ModuleLog {
    private const val TAG = "SportEditor"

    @Volatile
    private var host: XposedModule? = null

    fun bind(module: XposedModule) {
        host = module
    }

    fun i(scope: String, msg: String) {
        runCatching { Log.i(TAG, "[$scope] $msg") }
        runCatching { host?.log(Log.INFO, TAG, "[$scope] $msg") }
    }

    fun w(scope: String, msg: String, t: Throwable? = null) {
        runCatching { if (t != null) Log.w(TAG, "[$scope] $msg", t) else Log.w(TAG, "[$scope] $msg") }
        runCatching {
            if (t != null) host?.log(Log.WARN, TAG, "[$scope] $msg", t)
            else host?.log(Log.WARN, TAG, "[$scope] $msg")
        }
    }

    fun e(scope: String, msg: String, t: Throwable? = null) {
        runCatching { if (t != null) Log.e(TAG, "[$scope] $msg", t) else Log.e(TAG, "[$scope] $msg") }
        runCatching {
            if (t != null) host?.log(Log.ERROR, TAG, "[$scope] $msg", t)
            else host?.log(Log.ERROR, TAG, "[$scope] $msg")
        }
    }
}
