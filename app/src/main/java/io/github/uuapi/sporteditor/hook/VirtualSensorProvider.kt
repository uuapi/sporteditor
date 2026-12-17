package io.github.uuapi.sporteditor.hook

import android.hardware.Sensor
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.SimulateMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.module.ModuleLog
import java.util.concurrent.ConcurrentHashMap

/**
 * Sensor virtualization (T5): when [SimulateMode.FULL] is active, `getDefaultSensor(int)` and
 * `getSensorList(int)` return a mock [Sensor] for step / IMU types the device does not expose.
 * Best effort: any reflection failure keeps the original framework result.
 */
internal object VirtualSensorProvider {
    private const val SCOPE = "VirtualSensor"

    private val SIMULATED = setOf(
        Sensor.TYPE_STEP_COUNTER,
        Sensor.TYPE_STEP_DETECTOR,
        Sensor.TYPE_ACCELEROMETER,
        Sensor.TYPE_GYROSCOPE,
        Sensor.TYPE_ROTATION_VECTOR,
    )

    private val cache = ConcurrentHashMap<Int, Sensor?>()

    fun install(module: XposedModule, classLoader: ClassLoader, configProvider: () -> StepConfig) {
        val classes = listOf("android.hardware.SensorManager", "android.hardware.SystemSensorManager")
        var installed = 0
        for (className in classes) {
            val cls = runCatching { Class.forName(className, false, classLoader) }.getOrNull() ?: continue

            val defaultSensor = runCatching { cls.getDeclaredMethod("getDefaultSensor", Int::class.javaPrimitiveType) }.getOrNull()
            if (defaultSensor != null) {
                runCatching {
                    module.hook(defaultSensor)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val result = chain.proceed()
                            val type = chain.getArg(0) as? Int
                            if (result == null && type != null && type in SIMULATED && fullMode(configProvider)) {
                                mockSensor(classLoader, type) ?: result
                            } else {
                                result
                            }
                        }
                    installed++
                }.onFailure { ModuleLog.w(SCOPE, "getDefaultSensor hook failed on $className", it) }
            }

            val sensorList = runCatching { cls.getDeclaredMethod("getSensorList", Int::class.javaPrimitiveType) }.getOrNull()
            if (sensorList != null) {
                runCatching {
                    module.hook(sensorList)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val result = chain.proceed()
                            val type = chain.getArg(0) as? Int
                            if (result is List<*> && result.isEmpty() && type != null && type in SIMULATED &&
                                fullMode(configProvider)
                            ) {
                                listOfNotNull(mockSensor(classLoader, type))
                            } else {
                                result
                            }
                        }
                    installed++
                }.onFailure { ModuleLog.w(SCOPE, "getSensorList hook failed on $className", it) }
            }
        }
        if (installed > 0) ModuleLog.i(SCOPE, "virtual sensor hooks installed=$installed")
    }

    private fun fullMode(configProvider: () -> StepConfig): Boolean {
        val cfg = runCatching { configProvider() }.getOrNull() ?: return false
        return cfg.enabled && cfg.simulate == SimulateMode.FULL
    }

    private fun mockSensor(classLoader: ClassLoader, type: Int): Sensor? =
        cache.getOrPut(type) { runCatching { create(classLoader, type) }.getOrNull() }

    private fun create(classLoader: ClassLoader, type: Int): Sensor? {
        val sensorClass = runCatching { classLoader.loadClass("android.hardware.Sensor") }.getOrNull() ?: return null
        val sensor: Sensor = runCatching {
            sensorClass.getDeclaredConstructor().apply { isAccessible = true }.newInstance() as Sensor
        }.getOrNull() ?: runCatching {
            val unsafeClass = Class.forName("sun.misc.Unsafe")
            val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
            unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, sensorClass) as Sensor
        }.getOrNull() ?: return null

        val typeSet = setInt(sensor, listOf("mType", "type"), type) || setIntMethod(sensor, listOf("setType"), type)
        if (!typeSet) return null
        setString(sensor, listOf("mName", "name"), nameFor(type))
        setString(sensor, listOf("mVendor", "vendor"), "SportEditor")
        setInt(sensor, listOf("mVersion", "version"), 1)
        setInt(sensor, listOf("mHandle", "handle"), 0x7F00 + type)
        setFloat(sensor, listOf("mMaxRange", "maxRange"), 1000f)
        setFloat(sensor, listOf("mResolution", "resolution"), 1f)
        setFloat(sensor, listOf("mPower", "power"), 0.1f)
        setInt(sensor, listOf("mMinDelay", "minDelay"), 0)
        ModuleLog.i(SCOPE, "mock sensor created type=$type")
        return sensor
    }

    private fun nameFor(type: Int): String = when (type) {
        Sensor.TYPE_STEP_COUNTER -> "SportEditor Step Counter"
        Sensor.TYPE_STEP_DETECTOR -> "SportEditor Step Detector"
        Sensor.TYPE_ACCELEROMETER -> "SportEditor Accelerometer"
        Sensor.TYPE_GYROSCOPE -> "SportEditor Gyroscope"
        Sensor.TYPE_ROTATION_VECTOR -> "SportEditor Rotation Vector"
        else -> "SportEditor Sensor $type"
    }

    private fun setInt(target: Any, names: List<String>, value: Int): Boolean {
        for (name in names) {
            val field = runCatching { target.javaClass.getDeclaredField(name).apply { isAccessible = true } }.getOrNull() ?: continue
            if (runCatching { field.setInt(target, value) }.isSuccess) return true
        }
        return false
    }

    private fun setIntMethod(target: Any, names: List<String>, value: Int): Boolean {
        for (name in names) {
            val method = runCatching { target.javaClass.getMethod(name, Int::class.javaPrimitiveType) }.getOrNull() ?: continue
            if (runCatching { method.invoke(target, value) }.isSuccess) return true
        }
        return false
    }

    private fun setString(target: Any, names: List<String>, value: String) {
        for (name in names) {
            val field = runCatching { target.javaClass.getDeclaredField(name).apply { isAccessible = true } }.getOrNull() ?: continue
            if (runCatching { field.set(target, value) }.isSuccess) return
        }
    }

    private fun setFloat(target: Any, names: List<String>, value: Float) {
        for (name in names) {
            val field = runCatching { target.javaClass.getDeclaredField(name).apply { isAccessible = true } }.getOrNull() ?: continue
            if (runCatching { field.setFloat(target, value) }.isSuccess) return
        }
    }
}
