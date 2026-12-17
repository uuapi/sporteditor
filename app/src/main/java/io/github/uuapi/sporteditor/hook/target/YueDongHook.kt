package io.github.uuapi.sporteditor.hook.target

import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.core.StepMode
import io.github.uuapi.sporteditor.module.ModuleLog
import java.util.Calendar

/**
 * 悦动圈业务漏斗 Hook (T4-1).
 *
 * The app uses software step detection, unregisters the hardware pedometer within ~50 ms and
 * validates timestamps in `DeamonFootDBHelper.stepInc(st, et)`. We only rewrite the `step`
 * argument of `ServiceAutoStep.onStepDetectAdd(int, long, long)` and leave `st` / `et` untouched,
 * because moving timestamps backwards makes `stepInc` reject the sample.
 */
object YueDongHook {
    private const val SCOPE = "YueDongHook"
    private const val CLASS_NAME = "com.yuedong.sport.controller.stepdetect.ServiceAutoStep"
    private const val METHOD_NAME = "onStepDetectAdd"

    fun install(module: XposedModule, classLoader: ClassLoader, configProvider: () -> StepConfig): Boolean {
        val cls = runCatching { classLoader.loadClass(CLASS_NAME) }.getOrNull() ?: return false
        val methods = runCatching {
            cls.declaredMethods.filter { it.name == METHOD_NAME && it.parameterTypes.size >= 3 }
        }.getOrDefault(emptyList())
        if (methods.isEmpty()) return false

        var hooked = 0
        for (method in methods) {
            runCatching {
                module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { chain ->
                        val cfg = runCatching { configProvider() }.getOrNull()
                        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                        val step = chain.getArg(0) as? Int
                        if (cfg != null && step != null && step > 0 &&
                            cfg.mode != StepMode.REPLACE && StepEngine.isActive(cfg, hour)
                        ) {
                            val scaled = (step.toLong() * cfg.m).coerceAtMost(cfg.max.toLong()).toInt()
                            chain.proceed(arrayOf<Any?>(scaled, chain.getArg(1), chain.getArg(2)))
                        } else {
                            chain.proceed()
                        }
                    }
                hooked++
            }.onFailure { ModuleLog.w(SCOPE, "hook $CLASS_NAME.$METHOD_NAME failed", it) }
        }
        if (hooked > 0) ModuleLog.i(SCOPE, "hooked $hooked method(s) on $CLASS_NAME.$METHOD_NAME")
        return hooked > 0
    }
}
