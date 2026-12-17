package io.github.uuapi.sporteditor.hook.target

import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.module.ModuleLog
import java.lang.reflect.Method
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

/**
 * OPPO Health data-engine hook (T4-4, best effort / version dependent).
 *
 * Instead of faking sensors, OPPO Health accepts structured records through
 * `com.heytap.databaseengine.api.SportHealthDataAPI.insertSportHealthData(...)` with
 * `DataInsertOption` / `DataReadOption`. Class names and option shapes change between ColorOS
 * releases, so this hook only:
 *  - detects the API and logs that it is present;
 *  - walks record objects passed as arguments and calls `setSteps(int/long)` when available,
 *    raising the value to `config.max`.
 * If the API or its record model cannot be matched, the generic sensor hooks remain in charge.
 */
object OppoHealthHook {
    private const val SCOPE = "OppoHealthHook"
    private val API_CLASSES = listOf(
        "com.heytap.databaseengine.api.SportHealthDataAPI",
        "com.heytap.databaseengine.api.ISportHealthDataAPI",
    )
    private val loggedPatch = AtomicBoolean(false)

    fun install(module: XposedModule, classLoader: ClassLoader, configProvider: () -> StepConfig): Boolean {
        var hooked = 0
        for (className in API_CLASSES) {
            val cls = runCatching { classLoader.loadClass(className) }.getOrNull() ?: continue
            val methods = runCatching {
                cls.declaredMethods.filter { it.name == "insertSportHealthData" }
            }.getOrDefault(emptyList())
            for (method in methods) {
                runCatching {
                    module.hook(method)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val cfg = runCatching { configProvider() }.getOrNull()
                            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                            if (cfg == null || !StepEngine.isActive(cfg, hour)) return@intercept chain.proceed()
                            val target = cfg.max.toLong()
                            val args = chain.args.toTypedArray()
                            var changed = false
                            for (i in args.indices) {
                                val arg = args[i] ?: continue
                                if (isPrimitiveNumber(arg)) continue
                                if (raiseSteps(arg, target)) changed = true
                            }
                            if (changed) {
                                if (loggedPatch.compareAndSet(false, true)) {
                                    ModuleLog.i(SCOPE, "insertSportHealthData record patched to $target")
                                }
                                chain.proceed(args)
                            } else {
                                chain.proceed()
                            }
                        }
                    hooked++
                }.onFailure { ModuleLog.w(SCOPE, "hook $className.insertSportHealthData failed", it) }
            }
            if (hooked > 0) {
                ModuleLog.i(SCOPE, "$className insertSportHealthData hooked=$hooked")
                break
            }
        }
        return hooked > 0
    }

    private fun isPrimitiveNumber(value: Any): Boolean = value is Number || value is Boolean

    /** Calls `setSteps(int|long)` on a record-like object when present. */
    private fun raiseSteps(target: Any, steps: Long): Boolean {
        val methods: Array<Method> = runCatching { target.javaClass.methods }.getOrDefault(emptyArray())
        for (method in methods) {
            val name = method.name
            if (!name.equals("setSteps", ignoreCase = true) && !name.equals("setStep", ignoreCase = true)) continue
            if (method.parameterTypes.size != 1) continue
            val param = method.parameterTypes[0]
            val ok = runCatching {
                when (param) {
                    Long::class.javaPrimitiveType -> { method.invoke(target, steps); true }
                    Int::class.javaPrimitiveType -> { method.invoke(target, steps.toInt()); true }
                    java.lang.Long::class.java -> { method.invoke(target, java.lang.Long.valueOf(steps)); true }
                    Integer::class.java -> { method.invoke(target, Integer.valueOf(steps.toInt())); true }
                    else -> false
                }
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }
}
