package io.github.uuapi.sporteditor.hook

import android.hardware.Sensor
import android.os.SystemClock
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.module.ModuleLog
import io.github.uuapi.sporteditor.target.TargetApp
import java.lang.reflect.Field
import java.time.LocalDate
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

/**
 * Step editing through the framework sensor queue (T1 + T2 + T3 + T5).
 *
 * Modes (per target):
 *  - `REWRITE`: keep real sensor events, rewrite the step value with the daily-budget transformer;
 *  - `REPLACE`: suppress real step events in `dispatchSensorEvent` and let [StepDelivery] feed
 *    synthetic events (with optional synthetic IMU) to every registered listener.
 *
 * The handle → sensor type resolution goes through [SensorRegistry] (registration hook first,
 * `mHandleToSensor` and `mSensorsEvents` as fallbacks).
 */
object SensorHooks {
    private const val SCOPE = "SensorHooks"
    private const val QUEUE_CLASS = "android.hardware.SystemSensorManager\$SensorEventQueue"
    private const val EVENTS_FIELD = "mSensorsEvents"

    /** Restored on libxposed hot reload: handle mapping survives, listener objects cannot. */
    @Volatile
    private var lastRegistry: SensorRegistry? = null

    fun exportHandleTypes(): Map<Int, Int> = lastRegistry?.snapshot() ?: emptyMap()

    fun importHandleTypes(snapshot: Map<Int, Int>) {
        runCatching { lastRegistry?.restore(snapshot) }
    }

    fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        target: TargetApp,
        configProvider: () -> StepConfig,
    ) {
        val packageName = target.packageName
        val registry = SensorRegistry(packageName)
        lastRegistry = registry
        val delivery = StepDelivery(packageName, configProvider)
        val store = DailyStateStore(packageName)

        installDispatch(module, classLoader, packageName, configProvider, store, registry, delivery)
        registry.install(module, classLoader, delivery)
        VirtualSensorProvider.install(module, classLoader, configProvider)
    }

    private fun installDispatch(
        module: XposedModule,
        classLoader: ClassLoader,
        packageName: String,
        configProvider: () -> StepConfig,
        store: DailyStateStore,
        registry: SensorRegistry,
        delivery: StepDelivery,
    ) {
        val queueClass = runCatching { Class.forName(QUEUE_CLASS, false, classLoader) }.getOrNull()
        if (queueClass == null) {
            ModuleLog.w(SCOPE, "$packageName: $QUEUE_CLASS not found")
            return
        }
        val dispatchMethods = runCatching {
            queueClass.declaredMethods.filter {
                it.name == "dispatchSensorEvent" &&
                    it.parameterTypes.size == 4 &&
                    it.parameterTypes[1] == FloatArray::class.java
            }
        }.getOrDefault(emptyList())
        val eventsField: Field? = runCatching {
            queueClass.getDeclaredField(EVENTS_FIELD).apply { isAccessible = true }
        }.getOrNull()
        if (dispatchMethods.isEmpty()) {
            ModuleLog.w(SCOPE, "$packageName: dispatchSensorEvent unavailable")
            return
        }

        val states = ConcurrentHashMap<Int, StepEngine.DailyStepState>()
        val saved = ConcurrentHashMap<Int, Boolean>()

        for (method in dispatchMethods) {
            runCatching {
                module.hook(method)
                    .setPriority(XposedInterface.PRIORITY_DEFAULT)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept { chain ->
                        var suppress = false
                        runCatching {
                            val handle = chain.getArg(0) as? Int ?: return@runCatching
                            val values = chain.getArg(1) as? FloatArray ?: return@runCatching
                            if (values.isEmpty()) return@runCatching

                            val type = registry.typeOf(handle, chain.thisObject, eventsField)
                            if (type != Sensor.TYPE_STEP_COUNTER && type != Sensor.TYPE_STEP_DETECTOR) {
                                return@runCatching
                            }
                            val cfg = configProvider()
                            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

                            if (cfg.delivery == DeliveryMode.REPLACE) {
                                // Own the stream: block the real step event, remember the hardware counter.
                                suppress = true
                                if (type == Sensor.TYPE_STEP_COUNTER) delivery.observeHardwareCounter(values[0])
                                return@runCatching
                            }

                            if (!StepEngine.isActive(cfg, hour)) return@runCatching
                            val incremental = type == Sensor.TYPE_STEP_DETECTOR
                            val previous = states[type] ?: store.load(type)?.also { states[type] = it }
                            val result = StepEngine.transformDaily(
                                raw = values[0],
                                config = cfg,
                                previous = previous,
                                epochDay = LocalDate.now().toEpochDay(),
                                elapsedRealtime = SystemClock.elapsedRealtime(),
                                hour = hour,
                                incremental = incremental,
                                seed = "$packageName.$type",
                            )
                            values[0] = result.value
                            states[type] = result.state
                            if (saved.putIfAbsent(type, true) == null || shouldPersist(result.state, previous)) {
                                store.save(type, result.state)
                            }
                        }.onFailure { ModuleLog.w(SCOPE, "$packageName: dispatch hook failed", it) }
                        if (suppress) null else chain.proceed()
                    }
            }.onFailure { ModuleLog.w(SCOPE, "$packageName: failed to hook ${method.name}", it) }
        }
        ModuleLog.i(SCOPE, "$packageName: dispatchSensorEvent hooks=${dispatchMethods.size}")
    }

    /** Persist when the day or the reported value changed, or every event (cheap in-memory apply). */
    private fun shouldPersist(current: StepEngine.DailyStepState, previous: StepEngine.DailyStepState?): Boolean =
        previous == null || previous.epochDay != current.epochDay || previous.lastReported != current.lastReported
}
