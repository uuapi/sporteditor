package io.github.uuapi.sporteditor.module

import android.annotation.SuppressLint
import android.content.Context
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.atomic.AtomicReference

/**
 * Captures the target application's Context without hidden-API reflection where possible.
 *
 * Primary hook: `Application.attach(Context)` runs for every process before `onCreate`, and its
 * `thisObject` is the Application itself (a Context). Fallback: `ActivityThread.currentApplication()`
 * via reflection, which is only used if the attach hook failed to install.
 */
object TargetContext {
    private const val SCOPE = "TargetContext"
    private val ref = AtomicReference<Context?>(null)

    fun capture(context: Context?) {
        if (context == null) return
        val app = context.applicationContext ?: context
        ref.set(app)
    }

    @SuppressLint("PrivateApi")
    fun current(): Context? {
        ref.get()?.let { return it }
        val fromThread = runCatching {
            val at = Class.forName("android.app.ActivityThread")
            val thread = at.getMethod("currentActivityThread").invoke(null)
            at.getMethod("getApplication").invoke(thread) as? Context
        }.getOrNull()
        if (fromThread != null) capture(fromThread)
        return fromThread
    }

    fun install(module: XposedModule, classLoader: ClassLoader) {
        val appClass = runCatching { classLoader.loadClass("android.app.Application") }.getOrNull() ?: return
        val attach = runCatching { appClass.getDeclaredMethod("attach", Context::class.java) }.getOrNull() ?: return
        runCatching {
            module.hook(attach)
                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                .intercept { chain ->
                    runCatching {
                        val ctx = chain.thisObject as? Context ?: chain.getArg(0) as? Context
                        capture(ctx)
                    }
                    chain.proceed()
                }
            ModuleLog.i(SCOPE, "Application.attach captured")
        }.onFailure { ModuleLog.w(SCOPE, "Application.attach hook failed; falling back to ActivityThread", it) }
    }
}
