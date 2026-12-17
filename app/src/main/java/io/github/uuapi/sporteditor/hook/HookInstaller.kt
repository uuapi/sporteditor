package io.github.uuapi.sporteditor.hook

import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.module.ModuleLog
import io.github.uuapi.sporteditor.target.HookStrategy
import io.github.uuapi.sporteditor.target.TargetApp

/** Dispatches a target package to the hook chain matching its [HookStrategy]. */
object HookInstaller {
    private const val SCOPE = "HookInstaller"

    fun install(module: XposedModule, classLoader: ClassLoader, dataDir: String, target: TargetApp) {
        ModuleLog.i(SCOPE, "installing ${target.packageName} via ${target.strategy.name}")
        when (target.strategy) {
            HookStrategy.ALIPAY -> AlipayHook.install(module, classLoader, target)
            HookStrategy.WECHAT -> {
                SensorHooks.installDispatch(module, classLoader, target, synthetic = true)
                WeChatHook.install(target, dataDir)
            }
            HookStrategy.SENSOR_LISTENER -> {
                SensorHooks.installDispatch(module, classLoader, target, synthetic = true)
                SensorHooks.installRegisterListener(module, classLoader, target)
            }
            HookStrategy.SENSOR -> SensorHooks.installDispatch(module, classLoader, target, synthetic = true)
        }
    }
}
