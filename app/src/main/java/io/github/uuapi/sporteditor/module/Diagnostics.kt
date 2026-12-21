package io.github.uuapi.sporteditor.module

/**
 * Root-based diagnostics for the manager app.
 *
 * Target processes persist their daily state in
 * `/data/data/<pkg>/shared_prefs/sporteditor_state.xml`; with root we can read those files and
 * `logcat -s SportEditor` without needing the target process to expose anything.
 * All calls fail open and return empty results when `su` is unavailable.
 */
object Diagnostics {

    /** Parsed state of one target process. */
    data class TargetState(
        val packageName: String,
        val lastReported: Map<Int, Float> = emptyMap(),
        val days: Map<Int, Long> = emptyMap(),
    )

    private val STATE_LINE = Regex(
        "name=\"(.+)\\.(-?\\d+)\\.(lastReported|day)\"\\s+value=\"([^\"]+)\"",
    )

    fun readTargetStates(packages: List<String>): List<TargetState> {
        if (packages.isEmpty()) return emptyList()
        val script = packages.joinToString("; ") { pkg ->
            "f=/data/data/$pkg/shared_prefs/sporteditor_state.xml; " +
                "if [ -r \$f ]; then echo @@$pkg; cat \$f; fi"
        }
        val output = exec(script) ?: return emptyList()
        return parseStates(output)
    }

    fun readLogs(maxLines: Int = 120): String {
        val lines = maxLines.coerceIn(20, 500)
        return exec("logcat -d -t 400 -s SportEditor 2>/dev/null | tail -n $lines")?.trim().orEmpty()
    }

    internal fun parseStates(output: String): List<TargetState> {
        val result = LinkedHashMap<String, MutableState>()
        var current: MutableState? = null
        for (rawLine in output.lineSequence()) {
            val line = rawLine.trim()
            if (line.startsWith("@@")) {
                val pkg = line.removePrefix("@@").trim()
                current = result.getOrPut(pkg) { MutableState(pkg) }
                continue
            }
            val match = STATE_LINE.find(line) ?: continue
            val state = current ?: continue
            val type = match.groupValues[2].toIntOrNull() ?: continue
            val value = match.groupValues[4].toDoubleOrNull() ?: continue
            when (match.groupValues[3]) {
                "lastReported" -> state.lastReported[type] = value.toFloat()
                "day" -> state.days[type] = value.toLong()
            }
        }
        return result.values.map { it.build() }
    }

    private class MutableState(val pkg: String) {
        val lastReported = LinkedHashMap<Int, Float>()
        val days = LinkedHashMap<Int, Long>()
        fun build() = TargetState(pkg, lastReported.toMap(), days.toMap())
    }

    private fun exec(command: String): String? = runCatching {
        val process = ProcessBuilder("su", "-c", command)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val exit = process.waitFor()
        if (exit == 0 || output.isNotBlank()) output else null
    }.getOrNull()
}
