package io.github.uuapi.sporteditor.hook

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import io.github.uuapi.sporteditor.core.ActivityRhythm
import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.ImuSynth
import io.github.uuapi.sporteditor.core.SimulateMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.module.ModuleLog
import java.lang.reflect.Constructor
import java.time.LocalDate
import java.util.Calendar
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns the listener registry and the synthetic event streams for [DeliveryMode.REPLACE] (T2/T5).
 *
 * - Listeners are tracked per Sensor **instance** (not per type) so `unregisterListener(listener,
 *   sensor)` follows the framework semantics.
 * - A listener registered for both STEP_COUNTER and STEP_DETECTOR receives one event per step,
 *   preferring the counter payload (cumulative value) over the detector payload (1.0).
 * - Synthetic steps honour the full step configuration: they feed the same daily-budget
 *   transformer ([StepEngine.transformDaily]) as REWRITE mode, so `mode`, `m`, `dailyLimit` and
 *   `jitter` all apply; a deterministic activity rhythm ([ActivityRhythm]) decides walking bursts
 *   and rest blocks instead of emitting a fixed rate 24/7.
 * - IMU sensors (accelerometer / gyroscope / rotation vector / pressure) are synthesised on a
 *   dedicated 50 Hz thread when `simulate != off`.
 * - Synthetic events are built through the hidden `SensorEvent(int)` constructor and delivered on
 *   the listener's registered Handler (main looper by default); failures are isolated per listener.
 */
internal class StepDelivery(
    private val packageName: String,
    private val configProvider: () -> StepConfig,
) {
    private class Subscription(
        val listener: SensorEventListener,
        val sensor: Sensor,
        val handler: Handler?,
        val isMock: Boolean = false,
    )

    private val byListener: MutableMap<SensorEventListener, MutableList<Subscription>> =
        Collections.synchronizedMap(IdentityHashMap())

    private val mainHandler = Handler(Looper.getMainLooper())
    private val eventCtor: Constructor<SensorEvent>? = runCatching {
        SensorEvent::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType).apply { isAccessible = true }
    }.getOrNull()

    private val store = DailyStateStore(packageName)

    // ---- step stream state ----
    private val stepScheduled = AtomicBoolean(false)
    @Volatile private var syntheticRaw = 0.0
    @Volatile private var counterBaseline: Long? = null
    @Volatile private var lastCadence = 0
    private var stepState: StepEngine.DailyStepState? = null
    private var synthLoaded = false

    // ---- IMU stream (50 Hz on its own thread) ----
    private val imuHandlerThread: HandlerThread by lazy {
        HandlerThread("SportEditorImu").apply { start() }
    }
    private val imuHandler: Handler by lazy { Handler(imuHandlerThread.looper) }
    private val imuScheduled = AtomicBoolean(false)

    private val stepTick = object : Runnable {
        override fun run() {
            stepScheduled.set(false)
            val cfg = runCatching { configProvider() }.getOrNull()
            if (cfg == null || !hasStepListeners(cfg.delivery)) {
                lastCadence = 0
                scheduleStep(IDLE_STEP_INTERVAL_MS)
                return
            }
            val calendar = Calendar.getInstance()
            val hour = calendar.get(Calendar.HOUR_OF_DAY)
            if (!StepEngine.isActive(cfg, hour)) {
                lastCadence = 0
                scheduleStep(IDLE_STEP_INTERVAL_MS)
                return
            }
            val now = System.currentTimeMillis()
            val minuteOfDay = hour * 60 + calendar.get(Calendar.MINUTE)
            val cadence = ActivityRhythm.cadenceAt(
                epochMinute = now / 60_000L,
                minuteOfDay = minuteOfDay,
                seed = "$packageName.rhythm",
                capCadence = cfg.cadence,
            )
            if (cadence > 0) {
                lastCadence = cadence
                syntheticRaw += 1.0
                deliverStep(cfg, hour)
                val interval = (60_000L / cadence).coerceIn(MIN_STEP_INTERVAL_MS, MAX_STEP_INTERVAL_MS)
                scheduleStep(interval)
            } else {
                // Resting / sleeping: wake at the next minute boundary (bounded) to check again.
                lastCadence = 0
                val toNextMinute = 60_000L - (now % 60_000L)
                scheduleStep(toNextMinute.coerceIn(500L, 5_000L))
            }
        }
    }

    private val imuTick = object : Runnable {
        override fun run() {
            imuScheduled.set(false)
            val cfg = runCatching { configProvider() }.getOrNull()
            if (cfg == null || !hasListeners()) return // register() restarts the loop
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val active = cfg.simulate != SimulateMode.OFF &&
                StepEngine.isActive(cfg, hour) &&
                hasImuListeners(cfg.delivery)
            if (active) {
                val cadence = when {
                    lastCadence > 0 -> lastCadence
                    cfg.cadence > 0 -> cfg.cadence
                    else -> DEFAULT_CADENCE
                }
                deliverImu(cfg.delivery, cadence)
                scheduleImu(IMU_INTERVAL_MS)
            } else {
                scheduleImu(IDLE_IMU_INTERVAL_MS)
            }
        }
    }

    fun register(listener: SensorEventListener, sensor: Sensor, handler: Handler?) {
        if (eventCtor == null) {
            ModuleLog.w(SCOPE, "$packageName: SensorEvent(int) unavailable; synthetic delivery disabled")
            return
        }
        synchronized(byListener) {
            val list = byListener.getOrPut(listener) { ArrayList() }
            if (list.none { it.sensor === sensor }) {
                list.add(Subscription(listener, sensor, handler, VirtualSensorProvider.isMock(sensor)))
            }
        }
        scheduleStep(0L)
        if (!imuScheduled.get()) scheduleImu(0L)
    }

    fun unregister(listener: SensorEventListener, sensor: Sensor?) {
        synchronized(byListener) {
            if (sensor == null) {
                byListener.remove(listener)
                return
            }
            val list = byListener[listener] ?: return
            val removed = list.removeAll { it.sensor === sensor }
            if (!removed) {
                // Equivalent-instance fallback: only when exactly one sensor of that type is registered.
                val sameType = list.filter { it.sensor.type == sensor.type }
                if (sameType.size == 1) list.remove(sameType[0])
            }
            if (list.isEmpty()) byListener.remove(listener)
        }
    }

    /** Records the real counter baseline so synthetic counters continue from hardware's value. */
    fun observeHardwareCounter(raw: Float) {
        if (counterBaseline != null) return
        val hardware = raw.toLong().coerceAtLeast(0L)
        counterBaseline = hardware
        // If synthetic ticks already ran against the placeholder baseline 0, shift the persisted
        // raw anchor by the hardware value so only synthetic steps count as delta.
        val st = stepState
        if (st != null && st.initialized) {
            val shifted = st.copy(
                baselineRaw = st.baselineRaw + hardware.toFloat(),
                lastRaw = st.lastRaw + hardware.toFloat(),
            )
            stepState = shifted
            store.save(StepEngine.SYNTH_STATE_KEY, shifted)
        }
    }

    fun hasListeners(): Boolean = synchronized(byListener) { byListener.isNotEmpty() }

    /**
     * In REPLACE mode every step listener is fed synthetically. In REWRITE mode only listeners
     * attached to a [VirtualSensorProvider] mock are fed, because real sensors still deliver
     * hardware events (which the REWRITE hook rewrites in place).
     */
    private fun syntheticTarget(delivery: DeliveryMode, sub: Subscription): Boolean =
        delivery == DeliveryMode.REPLACE || sub.isMock

    private fun isStepType(type: Int): Boolean =
        type == Sensor.TYPE_STEP_COUNTER || type == Sensor.TYPE_STEP_DETECTOR

    private fun isImuType(type: Int): Boolean =
        type == Sensor.TYPE_ACCELEROMETER ||
            type == Sensor.TYPE_GYROSCOPE ||
            type == Sensor.TYPE_ROTATION_VECTOR ||
            type == Sensor.TYPE_PRESSURE

    private fun hasStepListeners(delivery: DeliveryMode): Boolean = synchronized(byListener) {
        byListener.values.any { subs ->
            subs.any { isStepType(it.sensor.type) && syntheticTarget(delivery, it) }
        }
    }

    private fun hasImuListeners(delivery: DeliveryMode): Boolean = synchronized(byListener) {
        byListener.values.any { subs ->
            subs.any { isImuType(it.sensor.type) && syntheticTarget(delivery, it) }
        }
    }

    private fun scheduleStep(delayMs: Long) {
        if (stepScheduled.compareAndSet(false, true)) mainHandler.postDelayed(stepTick, delayMs)
    }

    private fun scheduleImu(delayMs: Long) {
        if (imuScheduled.compareAndSet(false, true)) imuHandler.postDelayed(imuTick, delayMs)
    }

    /**
     * Feeds one synthetic step through the shared daily-budget transformer and delivers the
     * resulting counter value (and detector event) to every step listener.
     */
    private fun deliverStep(cfg: StepConfig, hour: Int) {
        val raw = ((counterBaseline ?: 0L) + syntheticRaw).toFloat()
        val elapsed = SystemClock.elapsedRealtime()
        val epochDay = LocalDate.now().toEpochDay()
        val previous = resolveSyntheticState(raw, elapsed)
        val result = StepEngine.transformDaily(
            raw = raw,
            config = cfg,
            previous = previous,
            epochDay = epochDay,
            elapsedRealtime = elapsed,
            hour = hour,
            incremental = false,
            seed = "$packageName.synthetic",
        )
        stepState = result.state
        if (!synthLoaded || previous == null ||
            previous.epochDay != result.state.epochDay ||
            previous.lastReported != result.state.lastReported
        ) {
            store.save(StepEngine.SYNTH_STATE_KEY, result.state)
        }
        synthLoaded = true
        deliverStepEvents(result.value, cfg.delivery)
    }

    /**
     * Loads the synthetic stream state; on first use after switching from REWRITE mode it carries
     * the already reported value forward (with a fresh budget) so the counter never jumps back.
     */
    private fun resolveSyntheticState(raw: Float, elapsed: Long): StepEngine.DailyStepState? {
        if (synthLoaded) return stepState
        var state = stepState ?: store.load(StepEngine.SYNTH_STATE_KEY)?.copy(
            // Restart the raw anchor at the current hardware counter: real steps taken while the
            // target process was dead must not be counted as synthetic delta.
            baselineRaw = raw - syntheticRaw.toFloat(),
            lastRaw = raw,
            rawDeltaOffset = 0f,
            elapsedRealtime = elapsed,
            initialized = true,
        )
        if (state == null) {
            val rewritten = store.load(StepEngine.UNIFIED_STATE_KEY)
                ?: store.load(Sensor.TYPE_STEP_COUNTER)
                ?: store.load(Sensor.TYPE_STEP_DETECTOR)
            if (rewritten != null && rewritten.initialized && rewritten.lastReported > 0f) {
                state = StepEngine.DailyStepState(
                    epochDay = rewritten.epochDay,
                    baselineRaw = raw - syntheticRaw.toFloat(),
                    lastRaw = raw,
                    dayStartReported = rewritten.lastReported,
                    lastReported = rewritten.lastReported,
                    dailyBudget = 0,
                    autoCount = 0,
                    elapsedRealtime = elapsed,
                    rawDeltaOffset = 0f,
                    initialized = true,
                )
            }
        }
        stepState = state
        return state
    }

    private fun deliverStepEvents(counterValue: Float, delivery: DeliveryMode) {
        val snapshot: List<Subscription>
        synchronized(byListener) { snapshot = byListener.values.flatten() }
        if (snapshot.isEmpty()) return

        // One payload per listener: counter wins over detector so a listener registered for both
        // never receives two events for the same step.
        val payloadByListener = IdentityHashMap<SensorEventListener, Subscription>()
        for (sub in snapshot) {
            if (!isStepType(sub.sensor.type) || !syntheticTarget(delivery, sub)) continue
            val existing = payloadByListener[sub.listener]
            if (existing == null ||
                (existing.sensor.type != Sensor.TYPE_STEP_COUNTER && sub.sensor.type == Sensor.TYPE_STEP_COUNTER)
            ) {
                payloadByListener[sub.listener] = sub
            }
        }
        val now = SystemClock.elapsedRealtimeNanos()
        for (sub in payloadByListener.values) {
            val values = if (sub.sensor.type == Sensor.TYPE_STEP_COUNTER) {
                floatArrayOf(counterValue)
            } else {
                floatArrayOf(1f)
            }
            postEvent(sub, now, 3, values)
        }
    }

    private fun deliverImu(delivery: DeliveryMode, cadence: Int) {
        val snapshot: List<Subscription>
        synchronized(byListener) { snapshot = byListener.values.flatten() }
        val now = SystemClock.elapsedRealtimeNanos()
        for (sub in snapshot) {
            if (!syntheticTarget(delivery, sub)) continue
            when (sub.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> postEvent(sub, now, 3, ImuSynth.accel(now, cadence))
                Sensor.TYPE_GYROSCOPE -> postEvent(sub, now, 3, ImuSynth.gyro(now, cadence))
                Sensor.TYPE_ROTATION_VECTOR -> postEvent(sub, now, 3, ImuSynth.rotationVector(now, cadence))
                Sensor.TYPE_PRESSURE -> postEvent(sub, now, 3, floatArrayOf(ImuSynth.pressure(now)))
            }
        }
    }

    private fun postEvent(sub: Subscription, timestampNs: Long, accuracy: Int, values: FloatArray) {
        val ctor = eventCtor ?: return
        val handler = sub.handler ?: mainHandler
        val deliver = Runnable {
            runCatching {
                val event = ctor.newInstance(values.size.coerceAtLeast(1))
                event.sensor = sub.sensor
                event.timestamp = timestampNs
                event.accuracy = accuracy
                val target = event.values
                System.arraycopy(values, 0, target, 0, minOf(values.size, target.size))
                sub.listener.onSensorChanged(event)
            }.onFailure { ModuleLog.w(SCOPE, "$packageName: synthetic delivery failed", it) }
        }
        if (Looper.myLooper() == handler.looper) deliver.run() else handler.post(deliver)
    }

    private companion object {
        const val SCOPE = "StepDelivery"
        const val DEFAULT_CADENCE = 60
        const val IDLE_STEP_INTERVAL_MS = 500L
        const val MIN_STEP_INTERVAL_MS = 120L
        const val MAX_STEP_INTERVAL_MS = 2_000L
        const val IMU_INTERVAL_MS = 20L
        const val IDLE_IMU_INTERVAL_MS = 250L
    }
}
