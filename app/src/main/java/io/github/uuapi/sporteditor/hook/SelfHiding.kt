package io.github.uuapi.sporteditor.hook

import android.annotation.SuppressLint
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.module.ModuleLog
import java.lang.reflect.Array as ReflectArray

/**
 * Lightweight anti-detection layer for target processes.
 *
 *  - hides this module's package from `ApplicationPackageManager` list results
 *    (`getInstalledPackages`, `getInstalledApplications`, `queryIntent*`, ...);
 *  - removes module / framework frames from `Throwable.getStackTrace()` results so stack-trace
 *    scans do not reveal the injected code.
 *
 * Everything is fail-open: a failure to hook any method only logs a warning. No method is ever
 * changed for other packages; only entries matching [OWN_PACKAGE] are filtered.
 */
internal object SelfHiding {
    private const val SCOPE = "SelfHiding"
    const val OWN_PACKAGE = "io.github.uuapi.sporteditor"

    @Volatile
    private var installed = false

    private val FRAME_PREFIXES = listOf(
        OWN_PACKAGE,
        "io.github.libxposed",
        "de.robv.android.xposed",
        "LSPHooker",
        "LSPosed",
        "XposedBridge",
    )

    private val LIST_METHODS = setOf(
        "getInstalledPackages",
        "getInstalledPackagesAsUser",
        "getInstalledApplications",
        "getInstalledApplicationsAsUser",
        "queryIntentActivities",
        "queryIntentActivityOptions",
        "queryIntentServices",
        "queryIntentReceivers",
        "queryIntentProviders",
        "queryBroadcastReceivers",
    )

    fun install(module: XposedModule, classLoader: ClassLoader) {
        if (installed) return
        installed = true
        runCatching { installPackageFilters(module, classLoader) }
            .onFailure { ModuleLog.w(SCOPE, "package filter install failed", it) }
        runCatching { installStackTraceFilter(module, classLoader) }
            .onFailure { ModuleLog.w(SCOPE, "stack trace filter install failed", it) }
    }

    @SuppressLint("PrivateApi")
    private fun installPackageFilters(module: XposedModule, classLoader: ClassLoader) {
        val pmClass = runCatching {
            Class.forName("android.app.ApplicationPackageManager", false, classLoader)
        }.getOrNull() ?: runCatching {
            Class.forName("android.content.pm.PackageManager", false, classLoader)
        }.getOrNull() ?: return
        var count = 0
        for (method in pmClass.declaredMethods) {
            if (method.name !in LIST_METHODS || method.returnType != List::class.java) continue
            runCatching {
                module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { chain -> filterList(chain.proceed()) }
                count++
            }.onFailure { ModuleLog.w(SCOPE, "package filter hook failed: ${method.name}", it) }
        }
        if (count > 0) ModuleLog.i(SCOPE, "package filters installed=$count")
    }

    private fun filterList(result: Any?): Any? {
        val list = result as? List<*> ?: return result
        var contains = false
        for (item in list) {
            if (packageOf(item) == OWN_PACKAGE) {
                contains = true
                break
            }
        }
        if (!contains) return result
        return list.filterNot { packageOf(it) == OWN_PACKAGE }
    }

    private fun packageOf(item: Any?): String? = when (item) {
        is PackageInfo -> item.packageName
        is ApplicationInfo -> item.packageName
        is ResolveInfo -> item.activityInfo?.packageName
            ?: item.serviceInfo?.packageName
            ?: item.providerInfo?.packageName
        else -> null
    }

    private fun installStackTraceFilter(module: XposedModule, classLoader: ClassLoader) {
        val throwableClass = runCatching { Class.forName("java.lang.Throwable", false, classLoader) }.getOrNull() ?: return
        val methods = runCatching {
            throwableClass.declaredMethods.filter { it.name == "getStackTrace" && it.parameterTypes.isEmpty() }
        }.getOrDefault(emptyList())
        var count = 0
        for (method in methods) {
            runCatching {
                module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { chain ->
                        val result = chain.proceed()
                        val frames = result as? Array<*> ?: return@intercept result
                        if (frames.none { isInternalFrame(it) }) return@intercept result
                        filterFrames(frames)
                    }
                count++
            }.onFailure { ModuleLog.w(SCOPE, "stack hook failed", it) }
        }
        if (count > 0) ModuleLog.i(SCOPE, "stack trace filters installed=$count")
    }

    private fun isInternalFrame(frame: Any?): Boolean {
        val className = (frame as? StackTraceElement)?.className ?: return false
        return FRAME_PREFIXES.any { className.startsWith(it) || className.contains(it) }
    }

    private fun filterFrames(frames: Array<*>): Any {
        val kept = frames.filterNot { isInternalFrame(it) }
        val out = ReflectArray.newInstance(StackTraceElement::class.java, kept.size)
        for (i in kept.indices) ReflectArray.set(out, i, kept[i])
        return out
    }
}
