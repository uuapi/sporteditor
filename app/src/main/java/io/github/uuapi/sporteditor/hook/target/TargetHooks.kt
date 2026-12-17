package io.github.uuapi.sporteditor.hook.target

import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.module.ModuleLog
import io.github.uuapi.sporteditor.target.TargetApp
import io.github.uuapi.sporteditor.target.TargetSpecial

/** Installs the app-specific hook chain selected by [TargetApp.special] (T4). */
object TargetHooks {
    private const val SCOPE = "TargetHooks"

    fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        target: TargetApp,
        configProvider: () -> StepConfig,
        dataDir: String,
    ) {
        if (target.special == TargetSpecial.NONE) return
        val installed = runCatching {
            when (target.special) {
                TargetSpecial.YUEDONG -> YueDongHook.install(module, classLoader, configProvider)
                TargetSpecial.WECHAT_GETTER -> WeChatStepHook.install(module, classLoader, configProvider)
                TargetSpecial.HUAWEI_MODEL -> HuaweiHealthHook.install(module, classLoader, configProvider, dataDir)
                TargetSpecial.OPPO_ENGINE -> OppoHealthHook.install(module, classLoader, configProvider)
                TargetSpecial.NONE -> false
            }
        }.getOrElse {
            ModuleLog.w(SCOPE, "${target.packageName}: ${target.special.name} hook threw", it)
            false
        }
        if (!installed) {
            ModuleLog.w(SCOPE, "${target.packageName}: ${target.special.name} unavailable, relying on generic hooks")
        }
    }
}
