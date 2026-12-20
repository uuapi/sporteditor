package io.github.uuapi.sporteditor.hook

import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.hook.target.TargetHooks
import io.github.uuapi.sporteditor.module.ModuleLog
import io.github.uuapi.sporteditor.module.TargetContext
import io.github.uuapi.sporteditor.target.HookStrategy
import io.github.uuapi.sporteditor.target.TargetApp

/**
 * Installs the hook chains of one target package:
 *
 *  1. [TargetContext] captures the Application Context (for the daily state store).
 *  2. Generic sensor pipeline ([SensorHooks]): dispatch rewrite / listener delivery / virtual sensors.
 *  3. App-specific hooks ([TargetHooks]): business funnel, model getter, data engine...
 *  4. Strategy extras: Alipay SDK hooks or the WeChat step file patcher.
 */
object HookInstaller {
    private const val SCOPE = "HookInstaller"

    fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        dataDir: String,
        target: TargetApp,
        configProvider: (String) -> StepConfig,
    ) {
        ModuleLog.i(SCOPE, "installing ${target.packageName} via ${target.strategy.name} special=${target.special.name}")
        TargetContext.install(module, classLoader)
        SelfHiding.install(module, classLoader)
        val provider = { configProvider(target.packageName) }

        when (target.strategy) {
            HookStrategy.ALIPAY -> AlipayHook.install(module, classLoader, target, provider)
            HookStrategy.WECHAT -> {
                SensorHooks.install(module, classLoader, target, provider)
                WeChatHook.install(target, dataDir, provider)
            }
            HookStrategy.SENSOR, HookStrategy.SENSOR_LISTENER -> {
                SensorHooks.install(module, classLoader, target, provider)
            }
        }
        TargetHooks.install(module, classLoader, target, provider, dataDir)
    }
}
