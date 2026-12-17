package io.github.uuapi.sporteditor.hook.target

import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.module.ModuleLog
import java.io.File
import java.lang.reflect.Method
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Huawei Health model-layer hook (T4-3).
 *
 * Huawei syncs with a "local ↔ cloud take the larger value" merge; writing a fake value into the
 * model (`configSteps(int)`) would be persisted into MMKV and survive disabling the module.
 * Therefore we only hook the **getter** side of `SportBasicInfo` (the real accessor is
 * `fetchSteps()`, not `getSteps()`): walk the class hierarchy and hook every no-arg method whose
 * name contains "step" and returns a number. The displayed target is `config.max`.
 *
 * When the module is disabled, the known step MMKV cache files are deleted once so the app can
 * fall back to the cloud's real value (the files are re-created by the app on the next sync).
 */
object HuaweiHealthHook {
    private const val SCOPE = "HuaweiHealthHook"
    private const val CLASS_NAME = "com.huawei.hwcloudmodel.model.unite.SportBasicInfo"
    private val MMKV_NAMES = listOf("10000", "10100", "20012", "20015", "xiaomi_step")
    private val cacheCleaned = AtomicBoolean(false)

    fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        configProvider: () -> StepConfig,
        dataDir: String,
    ): Boolean {
        val cls = runCatching { classLoader.loadClass(CLASS_NAME) }.getOrNull() ?: return false
        val methods = mutableListOf<Method>()
        var current: Class<*>? = cls
        while (current != null && current != Any::class.java) {
            methods += runCatching {
                current.declaredMethods.filter { m ->
                    m.parameterCount == 0 &&
                        m.name.lowercase().contains("step") &&
                        isNumeric(m.returnType)
                }
            }.getOrDefault(emptyList())
            current = current.superclass
        }
        if (methods.isEmpty()) {
            ModuleLog.w(SCOPE, "no step getter found on $CLASS_NAME")
            return false
        }

        var hooked = 0
        for (method in methods.distinctBy { it.name }) {
            runCatching {
                method.isAccessible = true
                module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { chain ->
                        val result = chain.proceed()
                        val cfg = runCatching { configProvider() }.getOrNull()
                        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                        if (cfg == null || !StepEngine.isActive(cfg, hour)) {
                            if (cacheCleaned.compareAndSet(false, true)) clearCacheAsync(dataDir)
                            return@intercept result
                        }
                        if (result !is Number) return@intercept result
                        val target = cfg.max.toLong()
                        when (method.returnType) {
                            Long::class.javaPrimitiveType -> target
                            Int::class.javaPrimitiveType -> target.toInt()
                            java.lang.Long::class.java -> java.lang.Long.valueOf(target)
                            Integer::class.java -> Integer.valueOf(target.toInt())
                            else -> result
                        }
                    }
                hooked++
            }.onFailure { ModuleLog.w(SCOPE, "hook ${method.name} failed", it) }
        }
        if (hooked > 0) {
            ModuleLog.i(SCOPE, "hooked $hooked getter(s): ${methods.joinToString { it.name }}")
        }
        return hooked > 0
    }

    private fun isNumeric(type: Class<*>): Boolean = type == Int::class.javaPrimitiveType ||
        type == Long::class.javaPrimitiveType ||
        type == Integer::class.java ||
        type == java.lang.Long::class.java

    private fun clearCacheAsync(dataDir: String) {
        if (dataDir.isBlank()) return
        Thread({
            runCatching {
                val dirs = listOf(File(dataDir, "files/mmkv"), File(dataDir, "mmkv"))
                for (dir in dirs) {
                    for (name in MMKV_NAMES) {
                        val file = File(dir, name)
                        if (file.exists()) {
                            file.delete()
                            File(dir, "$name.crc").delete()
                        }
                    }
                }
            }
        }, "SportEditor-HuaweiCache").apply {
            isDaemon = true
            start()
        }
    }
}
