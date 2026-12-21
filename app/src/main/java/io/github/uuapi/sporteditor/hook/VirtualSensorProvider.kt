package io.github.uuapi.sporteditor.hook

import android.annotation.SuppressLint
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
        Sensor.TYPE_PRESSURE,
    )

    private val cache = ConcurrentHashMap<Int, Sensor?>()

    fun install(module: XposedModule, classLoader: ClassLoader, configProvider: () -> StepConfig) {
        val classes = listOf("android.hardware.SensorManager", "android.hardware.SystemSensorManager")
        var installed = 0
        for (className in classes) {
            val cls = runCatching { Class.forName(className, false, classLoader) }.getOrNull() ?: continue

            val defaultSensors = runCatching {
                cls.declaredMethods.filter {
                    it.name == "getDefaultSensor" && it.parameterTypes.firstOrNull() == Int::class.javaPrimitiveType
                }
            }.getOrDefault(emptyList())
            for (defaultSensor in defaultSensors) {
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

    /** True when [sensor] is one of the mock Sensor instances created by this provider. */
    fun isMock(sensor: Sensor?): Boolean = sensor != null && cache.containsValue(sensor)

    private fun mockSensor(classLoader: ClassLoader, type: Int): Sensor? {
        cache[type]?.let { return it }
        // ConcurrentHashMap rejects null values, so failed creation must not be stored with getOrPut.
        val created = runCatching { create(classLoader, type) }.getOrNull() ?: return null
        return cache.putIfAbsent(type, created) ?: created
    }

    @SuppressLint("DiscouragedPrivateApi")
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
        setString(sensor, listOf("mVendor", "vendor"), vendorFor(type))
        setString(sensor, listOf("mStringType", "stringType"), stringTypeFor(type))
        setInt(sensor, listOf("mVersion", "version"), 1)
        setInt(sensor, listOf("mHandle", "handle"), 0x7F00 + type)
        setFloat(sensor, listOf("mMaxRange", "maxRange"), 1000f)
        setFloat(sensor, listOf("mResolution", "resolution"), 1f)
        setFloat(sensor, listOf("mPower", "power"), 0.1f)
        setInt(sensor, listOf("mMinDelay", "minDelay"), 0)
        ModuleLog.i(SCOPE, "mock sensor created type=$type")
        return sensor
    }

    /** Generic hardware-style names so the virtual sensor does not advertise a module name. */
    private fun nameFor(type: Int): String = when (type) {
        Sensor.TYPE_STEP_COUNTER -> "Step Counter Sensor"
        Sensor.TYPE_STEP_DETECTOR -> "Step Detector Sensor"
        Sensor.TYPE_ACCELEROMETER -> "LSM6DSO Accelerometer"
        Sensor.TYPE_GYROSCOPE -> "LSM6DSO Gyroscope"
        Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector Sensor"
        Sensor.TYPE_PRESSURE -> "BMP390 Pressure"
        else -> "Hardware Sensor $type"
    }

    private fun vendorFor(type: Int): String = when (type) {
        Sensor.TYPE_ROTATION_VECTOR -> "Bosch"
        else -> "STMicroelectronics"
    }

    private fun stringTypeFor(type: Int): String = when (type) {
        Sensor.TYPE_STEP_COUNTER -> "android.sensor.step_counter"
        Sensor.TYPE_STEP_DETECTOR -> "android.sensor.step_detector"
        Sensor.TYPE_ACCELEROMETER -> "android.sensor.accelerometer"
        Sensor.TYPE_GYROSCOPE -> "android.sensor.gyroscope"
        Sensor.TYPE_ROTATION_VECTOR -> "android.sensor.rotation_vector"
        Sensor.TYPE_PRESSURE -> "android.sensor.pressure"
        else -> "android.sensor.unknown"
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
