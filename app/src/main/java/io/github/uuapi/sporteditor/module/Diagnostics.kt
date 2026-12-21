package io.github.uuapi.sporteditor.module

import java.util.concurrent.TimeUnit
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

    /**
     * Runs a root shell command with a hard timeout. Output is drained on a daemon thread so a
     * large result cannot block the process, and a hanging `su` prompt is killed instead of
     * leaving the UI on its loading state forever.
     */
    private fun exec(command: String): String? = runCatching {
        val process = ProcessBuilder("su", "-c", command)
            .redirectErrorStream(true)
            .start()
        val output = StringBuffer()
        val reader = Thread({
            runCatching {
                process.inputStream.bufferedReader().use { buffer -> output.append(buffer.readText()) }
            }
        }, "SportEditorDiag").apply {
            isDaemon = true
            start()
        }
        val finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            return@runCatching null
        }
        reader.join(READER_JOIN_MS)
        val text = output.toString()
        if (process.exitValue() == 0 || text.isNotBlank()) text else null
    }.getOrNull()

    private const val TIMEOUT_SECONDS = 8L
    private const val READER_JOIN_MS = 1_000L
}
