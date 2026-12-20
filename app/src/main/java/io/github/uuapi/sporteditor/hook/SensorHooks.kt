package io.github.uuapi.sporteditor.hook

import android.hardware.Sensor
import android.os.SystemClock
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import io.github.uuapi.sporteditor.core.ActivityRhythm
import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.ImuSynth
import io.github.uuapi.sporteditor.core.SimulateMode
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
 *  - `REWRITE`: keep real sensor events, rewrite the step value with the daily-budget transformer
 *    (and, when `simulate != off`, replace IMU / pressure samples with walking-synchronised
 *    synthetic values during active bursts);
 *  - `REPLACE`: while editing is active, suppress real step events and let [StepDelivery] feed
 *    synthetic events (daily-budget transformed, activity-rhythm paced) to every registered
 *    listener. When the switch is off or the end hour has passed, real events pass through
 *    untouched instead of being swallowed.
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
                            val isStep = type == Sensor.TYPE_STEP_COUNTER || type == Sensor.TYPE_STEP_DETECTOR
                            val isImu = type == Sensor.TYPE_ACCELEROMETER ||
                                type == Sensor.TYPE_GYROSCOPE ||
                                type == Sensor.TYPE_ROTATION_VECTOR ||
                                type == Sensor.TYPE_PRESSURE
                            if (!isStep && !isImu) return@runCatching

                            val cfg = configProvider()
                            val calendar = Calendar.getInstance()
                            val hour = calendar.get(Calendar.HOUR_OF_DAY)
                            val active = StepEngine.isActive(cfg, hour)

                            if (cfg.delivery == DeliveryMode.REPLACE) {
                                // Only own the streams while editing is actually enabled and
                                // inside the active window; otherwise let real events through.
                                if (!active) return@runCatching
                                if (isStep) {
                                    suppress = true
                                    if (type == Sensor.TYPE_STEP_COUNTER) delivery.observeHardwareCounter(values[0])
                                } else if (cfg.simulate != SimulateMode.OFF) {
                                    // Real IMU/pressure is replaced by the 50 Hz synthetic stream.
                                    suppress = true
                                }
                                return@runCatching
                            }

                            if (!active) return@runCatching

                            if (isStep) {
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
                                if (shouldPersist(result.state, previous)) store.save(type, result.state)
                            } else if (cfg.simulate != SimulateMode.OFF) {
                                // REWRITE + simulate: keep the real event stream but replace IMU /
                                // pressure samples with walking-synchronised values during bursts.
                                val minuteOfDay = hour * 60 + calendar.get(Calendar.MINUTE)
                                val cadence = ActivityRhythm.cadenceAt(
                                    epochMinute = System.currentTimeMillis() / 60_000L,
                                    minuteOfDay = minuteOfDay,
                                    seed = "$packageName.rhythm",
                                    capCadence = cfg.cadence,
                                )
                                if (cadence > 0) {
                                    val now = SystemClock.elapsedRealtimeNanos()
                                    when (type) {
                                        Sensor.TYPE_ACCELEROMETER ->
                                            copyInto(values, ImuSynth.accel(now, cadence))
                                        Sensor.TYPE_GYROSCOPE ->
                                            copyInto(values, ImuSynth.gyro(now, cadence))
                                        Sensor.TYPE_ROTATION_VECTOR ->
                                            copyInto(values, ImuSynth.rotationVector(now, cadence))
                                        Sensor.TYPE_PRESSURE ->
                                            values[0] = ImuSynth.pressure(now)
                                    }
                                }
                            }
                        }.onFailure { ModuleLog.w(SCOPE, "$packageName: dispatch hook failed", it) }
                        if (suppress) null else chain.proceed()
                    }
            }.onFailure { ModuleLog.w(SCOPE, "$packageName: failed to hook ${method.name}", it) }
        }
        ModuleLog.i(SCOPE, "$packageName: dispatchSensorEvent hooks=${dispatchMethods.size}")
    }

    private fun copyInto(target: FloatArray, source: FloatArray) {
        System.arraycopy(source, 0, target, 0, minOf(source.size, target.size))
    }

    /** Persist when the day or the reported value changed, or every event (cheap in-memory apply). */
    private fun shouldPersist(current: StepEngine.DailyStepState, previous: StepEngine.DailyStepState?): Boolean =
        previous == null || previous.epochDay != current.epochDay || previous.lastReported != current.lastReported
}
