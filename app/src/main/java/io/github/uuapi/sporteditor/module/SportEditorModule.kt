package io.github.uuapi.sporteditor.module

import android.os.Bundle
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.uuapi.sporteditor.hook.HookInstaller
import io.github.uuapi.sporteditor.hook.SensorHooks
import io.github.uuapi.sporteditor.target.TargetCatalog
import java.util.concurrent.ConcurrentHashMap

/**
 * LSPosed entry point (libxposed API 102, T7).
 *
 * - Primary install path is `onPackageReady`, which exposes the package ClassLoader and the
 *   AppComponentFactory; `onPackageLoaded` is only used as a fallback on older frameworks.
 * - Hooks are skipped when the framework does not advertise remote-preference support
 *   (`PROP_CAP_REMOTE`), because the injected side would not be able to read any setting.
 * - Hot reload saves/restores the handle → sensor type map (listener objects cannot be
 *   serialized; listeners re-register on the next process start).
 */
class SportEditorModule : XposedModule() {

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        super.onModuleLoaded(param)
        ModuleLog.bind(this)
        val remote = hasRemotePreferences()
        if (remote) RemoteConfig.bind(this)
        ModuleLog.i(
            SCOPE,
            "module loaded api=$apiVersion framework=$frameworkName $frameworkVersion " +
                "remote=$remote process=${param.processName} system=${param.isSystemServer}",
        )
    }

    /** Fallback for frameworks older than API 102 that never deliver [onPackageReady]. */
    override fun onPackageLoaded(param: PackageLoadedParam) {
        super.onPackageLoaded(param)
        if (apiVersion < 102) ensureInstalled(param, param.defaultClassLoader)
    }

    override fun onPackageReady(param: PackageReadyParam) {
        super.onPackageReady(param)
        val loader = runCatching { param.classLoader }.getOrNull() ?: param.defaultClassLoader
        ensureInstalled(param, loader)
    }

    override fun onHotReloading(param: HotReloadingParam): Boolean {
        runCatching {
            val snapshot = SensorHooks.exportHandleTypes()
            val flat = IntArray(snapshot.size * 2)
            var i = 0
            for ((handle, type) in snapshot) {
                flat[i++] = handle
                flat[i++] = type
            }
            param.setSavedInstanceState(Bundle().apply { putIntArray(KEY_HANDLE_MAP, flat) })
            ModuleLog.i(SCOPE, "hot reloading: saved ${snapshot.size} handle mappings")
        }
        return super.onHotReloading(param)
    }

    override fun onHotReloaded(param: HotReloadedParam) {
        super.onHotReloaded(param)
        runCatching {
            ModuleLog.bind(this)
            if (hasRemotePreferences()) RemoteConfig.bind(this)
            val flat = (param.savedInstanceState as? Bundle)?.getIntArray(KEY_HANDLE_MAP)
            if (flat != null) {
                val map = HashMap<Int, Int>()
                var i = 0
                while (i + 1 < flat.size) {
                    map[flat[i]] = flat[i + 1]
                    i += 2
                }
                SensorHooks.importHandleTypes(map)
                ModuleLog.i(SCOPE, "hot reloaded: restored ${map.size} handle mappings")
            }
            // Shade the install guard so the new hook set can be installed again if the framework
            // re-announces its packages after a reload.
            installed.clear()
        }
    }

    private fun ensureInstalled(param: PackageLoadedParam, classLoader: ClassLoader?) {
        val target = TargetCatalog.find(param.packageName) ?: return
        if (!installed.add(target.packageName)) return

        ModuleLog.bind(this)
        if (!hasRemotePreferences()) {
            ModuleLog.w(SCOPE, "framework has no remote preference capability; hooks skipped for ${target.packageName}")
            return
        }
        RemoteConfig.bind(this)

        val loader = classLoader ?: param.defaultClassLoader
        val dataDir = runCatching { param.applicationInfo.dataDir }.getOrDefault("")
        runCatching {
            HookInstaller.install(this, loader, dataDir, target) { pkg -> RemoteConfig.forPackage(pkg) }
        }.onFailure { ModuleLog.e(SCOPE, "${target.packageName}: hook install failed", it) }
    }

    private fun hasRemotePreferences(): Boolean =
        (frameworkProperties and XposedInterface.PROP_CAP_REMOTE) != 0L

    private companion object {
        const val SCOPE = "SportEditorModule"
        const val KEY_HANDLE_MAP = "sporteditor.handleTypeMap"

        /** Guards against double installation when a process reports the same package twice. */
        val installed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    }
}
