package io.github.uuapi.sporteditor.module

import io.github.uuapi.sporteditor.core.ConfigKeys

/**
 * Publishes the manager app's JSON configuration to `Settings.Secure` through root.
 *
 * `settings put secure sporteditor_config '<json>'` is executed through `su -c`. The written
 * value is readable by every app (including the hooked target processes) via ContentResolver
 * without any permission and across SELinux app-data boundaries.
 */
object SecureConfigPublisher {

    data class Result(val ok: Boolean, val output: String)

    fun publish(json: String): Result {
        val quoted = "'" + json.replace("'", "'\\''") + "'"
        val command = "settings put secure ${ConfigKeys.SECURE_CONFIG_KEY} $quoted"
        return runCatching {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            val exit = process.waitFor()
            if (exit == 0) {
                Result(ok = true, output = output)
            } else {
                Result(ok = false, output = output.ifBlank { "settings exited with $exit" })
            }
        }.getOrElse {
            Result(ok = false, output = it.message ?: "su unavailable")
        }
    }
}
