package io.github.uuapi.sporteditor.hook.target

import android.hardware.Sensor
import android.hardware.SensorEvent
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.core.StepMode
import io.github.uuapi.sporteditor.module.ModuleLog
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

/**
 * WeChat in-app step hooks (T4-2).
 *
 * 1. Sport util getters (known class `com.tencent.mm.plugin.sport.model.c0` on WeChat 8.0.72–8.0.80):
 *    no-arg methods returning `long`/`int` whose value is in the step magnitude range 100..300000.
 *    This is the most version-agnostic path because WeChat itself normalises the per-brand sources.
 * 2. Step detector listeners (`MMSportStepDetector` / `PushSportStepDetector`): rewrite the
 *    `SensorEvent.values[0]` in `onSensorChanged` when the util getter path has not fired.
 *
 * The generic sensor hook and [io.github.uuapi.sporteditor.hook.WeChatHook] file patch stay as
 * fallbacks for versions where these class names changed.
 */
object WeChatStepHook {
    private const val SCOPE = "WeChatStepHook"
    private const val UTIL_CLASS = "com.tencent.mm.plugin.sport.model.c0"
    private val DETECTOR_CLASSES = listOf(
        "com.tencent.mm.plugin.sport.model.g",   // MMSportStepDetector
        "com.tencent.mm.plugin.sport.model.m",   // PushSportStepDetector
    )
    private val utilActive = AtomicBoolean(false)
    private val logged = AtomicBoolean(false)

    fun install(module: XposedModule, classLoader: ClassLoader, configProvider: () -> StepConfig): Boolean {
        utilActive.set(false)
        var hits = 0
        hits += hookUtilGetters(module, classLoader, configProvider)
        for (name in DETECTOR_CLASSES) hits += hookDetector(module, classLoader, name, configProvider)
        if (hits > 0) ModuleLog.i(SCOPE, "WeChat step hooks installed=$hits")
        return hits > 0
    }

    private fun hookUtilGetters(
        module: XposedModule,
        classLoader: ClassLoader,
        configProvider: () -> StepConfig,
    ): Int {
        val cls = runCatching { classLoader.loadClass(UTIL_CLASS) }.getOrNull() ?: return 0
        var hooked = 0
        for (method in runCatching { cls.declaredMethods.toList() }.getOrDefault(emptyList())) {
            if (method.parameterCount != 0 || method.name == "toString" || method.name == "hashCode") continue
            val type = method.returnType
            if (type != Long::class.javaPrimitiveType && type != Int::class.javaPrimitiveType) continue
            runCatching {
                method.isAccessible = true
                module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { chain ->
                        val result = chain.proceed()
                        val cfg = runCatching { configProvider() }.getOrNull()
                        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                        val real = (result as? Number)?.toDouble()
                        if (cfg == null || real == null || real < MIN_STEP_VALUE || real > MAX_STEP_VALUE ||
                            !StepEngine.isActive(cfg, hour)
                        ) {
                            return@intercept result
                        }
                        val faked = scale(real, cfg)
                        if (faked == real) return@intercept result
                        utilActive.set(true)
                        if (logged.compareAndSet(false, true)) {
                            ModuleLog.i(SCOPE, "util getter ${cls.simpleName}#${method.name}: $real -> $faked")
                        }
                        if (type == Long::class.javaPrimitiveType) faked.toLong() else faked.toInt()
                    }
                hooked++
            }.onFailure { ModuleLog.w(SCOPE, "hook ${cls.simpleName}#${method.name} failed", it) }
        }
        return hooked
    }

    private fun hookDetector(
        module: XposedModule,
        classLoader: ClassLoader,
        className: String,
        configProvider: () -> StepConfig,
    ): Int {
        val cls = runCatching { classLoader.loadClass(className) }.getOrNull() ?: return 0
        val methods = runCatching {
            cls.declaredMethods.filter {
                it.name == "onSensorChanged" && it.parameterTypes.size == 1 &&
                    it.parameterTypes[0] == SensorEvent::class.java
            }
        }.getOrDefault(emptyList())
        var hooked = 0
        for (method in methods) {
            runCatching {
                method.isAccessible = true
                module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { chain ->
                        if (!utilActive.get()) {
                            runCatching {
                                val event = chain.getArg(0) as? SensorEvent
                                val sensor = event?.sensor
                                if (event != null && sensor != null && sensor.type == Sensor.TYPE_STEP_COUNTER &&
                                    event.values.isNotEmpty()
                                ) {
                                    val cfg = configProvider()
                                    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                                    if (StepEngine.isActive(cfg, hour)) {
                                        val real = event.values[0].toDouble()
                                        val faked = scale(real, cfg)
                                        if (faked != real) event.values[0] = faked.toFloat()
                                    }
                                }
                            }
                        }
                        chain.proceed()
                    }
                hooked++
            }.onFailure { ModuleLog.w(SCOPE, "hook $className.onSensorChanged failed", it) }
        }
        return hooked
    }

    /** Absolute getter scaling: REPLACE -> m, otherwise raw * m, always clamped to `max`. */
    private fun scale(raw: Double, cfg: StepConfig): Double {
        val out = when (cfg.mode) {
            StepMode.REPLACE -> cfg.m.toDouble()
            else -> raw * cfg.m
        }
        return out.coerceAtMost(cfg.max.toDouble()).coerceAtLeast(0.0)
    }

    private const val MIN_STEP_VALUE = 100.0
    private const val MAX_STEP_VALUE = 300_000.0
}
