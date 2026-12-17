package io.github.uuapi.sporteditor.module

import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.uuapi.sporteditor.hook.HookInstaller
import io.github.uuapi.sporteditor.target.TargetCatalog
import java.util.concurrent.ConcurrentHashMap

/**
 * LSPosed entry point (libxposed API 102).
 *
 * LSPosed discovers this class through `META-INF/xposed/java_init.list`; the target package
 * list comes from `META-INF/xposed/scope.list` (`staticScope=true`).
 */
class SportEditorModule : XposedModule() {

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        super.onModuleLoaded(param)
        ModuleLog.bind(this)
        RemoteConfig.bind(this)
        ModuleLog.i(SCOPE, "module loaded process=${param.processName} system=${param.isSystemServer}")
    }

    override fun onPackageLoaded(param: PackageLoadedParam) {
        super.onPackageLoaded(param)
        val target = TargetCatalog.find(param.packageName) ?: return
        if (!installed.add(target.packageName)) return

        ModuleLog.bind(this)
        RemoteConfig.bind(this)
        val dataDir = runCatching { param.applicationInfo.dataDir }.getOrDefault("")
        runCatching { HookInstaller.install(this, param.defaultClassLoader, dataDir, target) }
            .onFailure { ModuleLog.e(SCOPE, "${target.packageName}: hook install failed", it) }
    }

    private companion object {
        const val SCOPE = "SportEditorModule"

        /** Guards against double installation when a process reports the same package twice. */
        val installed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    }
}
