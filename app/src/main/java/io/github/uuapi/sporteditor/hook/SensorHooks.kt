package io.github.uuapi.sporteditor.hook

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.util.SparseArray
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.module.ModuleLog
import io.github.uuapi.sporteditor.module.RemoteConfig
import io.github.uuapi.sporteditor.target.TargetApp
import java.lang.reflect.Field
import java.util.Calendar

/**
 * Step editing through the framework sensor queue.
 *
 * Two entry points are used:
 *  - `SystemSensorManager$SensorEventQueue.dispatchSensorEvent(int, float[], int, long)`:
 *    mutate the value array just before the app receives the event. This is the generic chain
 *    used for almost every target.
 *  - `SensorManager.registerListener(SensorEventListener, Sensor, int)`: swap the listener for
 *    a wrapper when the app listens to STEP_COUNTER / STEP_DETECTOR directly.
 *
 * A daemon injector can additionally call `dispatchSensorEvent` every 100 ms with synthetic
 * step values so pedometers keep counting while the device is stationary.
 */
object SensorHooks {
    private const val SCOPE = "SensorHooks"
    private const val QUEUE_CLASS = "android.hardware.SystemSensorManager\$SensorEventQueue"
    private const val EVENTS_FIELD = "mSensorsEvents"
    private const val SYNTHETIC_HANDLE = 5
    private const val INJECT_INTERVAL_MS = 100L

    /** State shared between the dispatch hook and the synthetic injector of one target. */
    private class StepState {
        @Volatile
        var queue: Any? = null
        var stepCounter: Int = 0
        var accelTick: Int = 0
        var syntheticTick: Int = 0
    }

    fun installDispatch(module: XposedModule, classLoader: ClassLoader, target: TargetApp, synthetic: Boolean) {
        val queueClass = runCatching { Class.forName(QUEUE_CLASS, false, classLoader) }.getOrNull()
        if (queueClass == null) {
            ModuleLog.w(SCOPE, "${target.packageName}: $QUEUE_CLASS not found")
            return
        }
        val dispatch = runCatching {
            queueClass.getDeclaredMethod(
                "dispatchSensorEvent",
                Int::class.javaPrimitiveType,
                FloatArray::class.java,
                Int::class.javaPrimitiveType,
                Long::class.javaPrimitiveType,
            )
        }.getOrNull()
        val eventsField = runCatching { queueClass.getDeclaredField(EVENTS_FIELD).apply { isAccessible = true } }.getOrNull()
        if (dispatch == null || eventsField == null) {
            ModuleLog.w(SCOPE, "${target.packageName}: dispatchSensorEvent/$EVENTS_FIELD unavailable")
            return
        }

        val state = StepState()
        module.hook(dispatch)
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .intercept { chain ->
                runCatching { onDispatch(chain, eventsField, target.packageName, state) }
                    .onFailure { ModuleLog.w(SCOPE, "${target.packageName}: dispatch hook failed", it) }
                chain.proceed()
            }
        ModuleLog.i(SCOPE, "${target.packageName}: dispatchSensorEvent hooked")

        if (synthetic) startInjector(dispatch, target.packageName, state)
    }

    private fun onDispatch(
        chain: XposedInterface.Chain,
        eventsField: Field,
        packageName: String,
        state: StepState,
    ) {
        val handle = chain.getArg(0) as? Int ?: return
        val values = chain.getArg(1) as? FloatArray ?: return
        val events = runCatching { eventsField.get(chain.thisObject) as? SparseArray<*> }.getOrNull() ?: return
        val sensor = (events.get(handle) as? SensorEvent)?.sensor ?: return
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val config = RemoteConfig.forPackage(packageName)
        if (!StepEngine.isActive(config, hour)) return

        when (sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                state.queue = chain.thisObject
                state.accelTick++
                StepEngine.applyAccel(values, state.accelTick)
            }
            Sensor.TYPE_STEP_COUNTER, Sensor.TYPE_STEP_DETECTOR -> {
                val result = StepEngine.nextStep(values[0], config, state.stepCounter, hour)
                values[0] = result.value
                state.stepCounter = result.counter
            }
        }
    }

    /** Injects synthetic step events into the queue captured from the first accelerometer event. */
    private fun startInjector(dispatch: java.lang.reflect.Method, packageName: String, state: StepState) {
        Thread({
            while (!Thread.currentThread().isInterrupted) {
                try {
                    Thread.sleep(INJECT_INTERVAL_MS)
                } catch (_: InterruptedException) {
                    break
                }
                runCatching {
                    val queue = state.queue ?: return@runCatching
                    val config = RemoteConfig.forPackage(packageName)
                    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    if (!StepEngine.isActive(config, hour) || !config.auto) return@runCatching
                    state.syntheticTick++
                    if (state.syntheticTick > config.max) state.syntheticTick = 0
                    dispatch.invoke(
                        queue,
                        SYNTHETIC_HANDLE,
                        floatArrayOf(state.syntheticTick.toFloat(), 0f, 0f),
                        3,
                        System.currentTimeMillis(),
                    )
                }
            }
        }, "SportEditor-Injector").apply {
            isDaemon = true
            start()
        }
    }

    /** Replaces the listener passed to SensorManager.registerListener for step sensors. */
    fun installRegisterListener(module: XposedModule, classLoader: ClassLoader, target: TargetApp) {
        val sensorManager = runCatching { Class.forName("android.hardware.SensorManager", false, classLoader) }.getOrNull()
        val register = runCatching {
            sensorManager?.getDeclaredMethod(
                "registerListener",
                SensorEventListener::class.java,
                Sensor::class.java,
                Int::class.javaPrimitiveType,
            )
        }.getOrNull()
        if (register == null) {
            ModuleLog.w(SCOPE, "${target.packageName}: registerListener unavailable")
            return
        }
        module.hook(register)
            .setPriority(XposedInterface.PRIORITY_DEFAULT)
            .intercept { chain ->
                val listener = chain.getArg(0) as? SensorEventListener
                val sensor = chain.getArg(1) as? Sensor
                if (listener != null && sensor != null &&
                    (sensor.type == Sensor.TYPE_STEP_COUNTER || sensor.type == Sensor.TYPE_STEP_DETECTOR)
                ) {
                    val wrapped = StepListenerWrapper(listener, target.packageName)
                    chain.proceed(arrayOf<Any?>(wrapped, sensor, chain.getArg(2)))
                } else {
                    chain.proceed()
                }
            }
        ModuleLog.i(SCOPE, "${target.packageName}: registerListener hooked")
    }

    private class StepListenerWrapper(
        private val delegate: SensorEventListener,
        private val packageName: String,
    ) : SensorEventListener {
        private var counter = 0

        override fun onSensorChanged(event: SensorEvent?) {
            if (event != null && event.values.isNotEmpty()) {
                runCatching {
                    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    val config = RemoteConfig.forPackage(packageName)
                    val result = StepEngine.nextStep(event.values[0], config, counter, hour)
                    event.values[0] = result.value
                    counter = result.counter
                }
            }
            delegate.onSensorChanged(event)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
            delegate.onAccuracyChanged(sensor, accuracy)
        }
    }
}
