package io.github.uuapi.sporteditor.hook

import android.annotation.SuppressLint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.os.Handler
import android.util.SparseArray
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.HandleTypeMap
import io.github.uuapi.sporteditor.module.ModuleLog
import java.lang.reflect.Field

/**
 * Builds and exposes the handle → sensor type map (T1).
 *
 * Sources, in priority order:
 *  1. `SystemSensorManager.registerListener*` captured `Sensor.getHandle()` (primary, available
 *     before the first event);
 *  2. `SystemSensorManager.mHandleToSensor` behind the queue's `mManager` field;
 *  3. `SensorEventQueue.mSensorsEvents` fallback (what the previous implementation used alone).
 *
 * The same registration hooks feed [StepDelivery] so REPLACE mode knows every listener.
 */
internal class SensorRegistry(private val packageName: String) {

    private val types = HandleTypeMap()

    fun snapshot(): Map<Int, Int> = types.snapshot()

    fun restore(snapshot: Map<Int, Int>) {
        snapshot.forEach { (handle, type) -> types.put(handle, type) }
    }

    fun typeOf(handle: Int, queue: Any?, eventsField: Field?): Int {
        types.get(handle)?.let { return it }
        val fromManager = runCatching { handleToSensor(queue)?.get(handle) as? Sensor }.getOrNull()?.type
        val fromEvents = runCatching {
            (eventsField?.get(queue) as? SparseArray<*>)?.get(handle) as? SensorEvent
        }.getOrNull()?.sensor?.type
        val resolved = fromManager ?: fromEvents ?: 0
        if (resolved > 0) types.put(handle, resolved)
        return resolved
    }

    @SuppressLint("PrivateApi")
    fun install(module: XposedModule, classLoader: ClassLoader, delivery: StepDelivery) {
        val managerClass = runCatching {
            Class.forName("android.hardware.SystemSensorManager", false, classLoader)
        }.getOrNull() ?: runCatching {
            Class.forName("android.hardware.SensorManager", false, classLoader)
        }.getOrNull()
        if (managerClass == null) {
            ModuleLog.w(SCOPE, "$packageName: SystemSensorManager/SensorManager not found")
            return
        }

        val registerMethods = runCatching {
            managerClass.declaredMethods.filter {
                it.name.startsWith("registerListener") && it.parameterTypes.any { p -> p == Sensor::class.java }
            }
        }.getOrDefault(emptyList())
        var registerHooks = 0
        for (method in registerMethods) {
            runCatching {
                module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { chain ->
                        val args = chain.args
                        val listener = args.firstOrNull { it is SensorEventListener } as? SensorEventListener
                        val sensor = args.firstOrNull { it is Sensor } as? Sensor
                        val handler = args.firstOrNull { it is Handler } as? Handler
                        val result = chain.proceed()
                        val isMock = sensor != null && VirtualSensorProvider.isMock(sensor)
                        var effective = result
                        runCatching {
                            if (sensor != null) {
                                sensorHandle(sensor)?.let { types.put(it, sensor.type) }
                                // Boolean false means registration was refused; Unit/null is a void success.
                                // Mock sensors are unknown to the framework, so accept them ourselves
                                // and let StepDelivery feed the synthetic stream to this listener.
                                if (listener != null && (result != false || isMock)) {
                                    delivery.register(listener, sensor, handler)
                                }
                                if (isMock && result == false) effective = true
                            }
                        }.onFailure { ModuleLog.w(SCOPE, "$packageName: register capture failed", it) }
                        effective
                    }
                registerHooks++
            }.onFailure { ModuleLog.w(SCOPE, "$packageName: failed to hook ${method.name}", it) }
        }

        val unregisterMethods = runCatching {
            managerClass.declaredMethods.filter {
                it.name.startsWith("unregisterListener") && it.parameterTypes.any { p -> p == SensorEventListener::class.java }
            }
        }.getOrDefault(emptyList())
        var unregisterHooks = 0
        for (method in unregisterMethods) {
            runCatching {
                module.hook(method)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { chain ->
                        runCatching {
                            val args = chain.args
                            val listener = args.firstOrNull { it is SensorEventListener } as? SensorEventListener
                            val sensor = args.firstOrNull { it is Sensor } as? Sensor
                            if (listener != null) delivery.unregister(listener, sensor)
                        }
                        chain.proceed()
                    }
                unregisterHooks++
            }.onFailure { ModuleLog.w(SCOPE, "$packageName: failed to hook ${method.name}", it) }
        }

        ModuleLog.i(
            SCOPE,
            "$packageName: listener mapping hooks register=$registerHooks unregister=$unregisterHooks " +
                "(${managerClass.name})",
        )
    }

    private fun sensorHandle(sensor: Sensor): Int? = runCatching {
        Sensor::class.java.getMethod("getHandle").invoke(sensor) as Int
    }.getOrNull()

    private fun handleToSensor(queue: Any?): Map<*, *>? {
        if (queue == null) return null
        val manager = runCatching {
            queue.javaClass.getDeclaredField("mManager").apply { isAccessible = true }.get(queue)
        }.getOrNull() ?: return null
        return runCatching {
            manager.javaClass.getDeclaredField("mHandleToSensor").apply { isAccessible = true }.get(manager) as? Map<*, *>
        }.getOrNull()
    }

    private companion object {
        const val SCOPE = "SensorRegistry"
    }
}
