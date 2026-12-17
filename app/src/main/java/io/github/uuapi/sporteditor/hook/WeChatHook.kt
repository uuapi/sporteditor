package io.github.uuapi.sporteditor.hook

import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.core.StepMode
import io.github.uuapi.sporteditor.module.ModuleLog
import io.github.uuapi.sporteditor.target.TargetApp
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.util.Calendar

/**
 * WeChat keeps its local pedometer counter in serialized files under
 * `<dataDir>/MicroMsg/{MM_stepcounter.cfg, PUSH_stepcounter.cfg, stepcounter.cfg}`.
 * A daemon thread bumps the stored counter while the edit window is open; sensor hooks
 * installed by [SensorHooks] cover the live SensorEvent queue in the same process.
 */
object WeChatHook {
    private const val SCOPE = "WeChatHook"
    private val FILE_NAMES = listOf("MM_stepcounter.cfg", "PUSH_stepcounter.cfg", "stepcounter.cfg")
    private const val FIRST_DELAY_MS = 3_000L
    private const val PERIOD_MS = 5_000L

    fun install(target: TargetApp, dataDir: String, configProvider: () -> StepConfig) {
        if (dataDir.isBlank()) {
            ModuleLog.w(SCOPE, "${target.packageName}: empty dataDir, skip step file patch")
            return
        }
        val dir = File(dataDir, "MicroMsg")
        Thread({
            try {
                Thread.sleep(FIRST_DELAY_MS)
            } catch (_: InterruptedException) {
                return@Thread
            }
            while (!Thread.currentThread().isInterrupted) {
                runCatching { patchAll(dir, target.packageName, configProvider) }
                    .onFailure { ModuleLog.w(SCOPE, "step file patch failed", it) }
                try {
                    Thread.sleep(PERIOD_MS)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }, "SportEditor-WeChat").apply {
            isDaemon = true
            start()
        }
        ModuleLog.i(SCOPE, "${target.packageName}: step file patcher started")
    }

    private fun patchAll(dir: File, packageName: String, configProvider: () -> StepConfig) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val config = configProvider()
        if (!StepEngine.isActive(config, hour)) return
        for (name in FILE_NAMES) {
            val file = File(dir, name)
            if (file.isFile) patchOne(file, config)
        }
    }

    private fun patchOne(file: File, config: StepConfig): Boolean {
        if (!file.canRead() || !file.canWrite()) return false
        val current = runCatching {
            ObjectInputStream(FileInputStream(file)).use { it.readObject() }
        }.getOrNull() as? Number ?: return false

        val before = current.toLong()
        val after = when (config.mode) {
            StepMode.MULTIPLY -> before * config.m
            StepMode.ADD, StepMode.AUTO -> before + config.m
            StepMode.REPLACE -> config.m.toLong()
        }
        if (after == before || after > config.dailyLimit) return false

        val replacement: Any = when (current) {
            is Int -> after.toInt()
            is Long -> after
            is Short -> after.toShort()
            is Byte -> after.toByte()
            is Float -> after.toFloat()
            is Double -> after.toDouble()
            else -> return false
        }
        return runCatching {
            ObjectOutputStream(FileOutputStream(file)).use { it.writeObject(replacement) }
            true
        }.getOrDefault(false)
    }
}
