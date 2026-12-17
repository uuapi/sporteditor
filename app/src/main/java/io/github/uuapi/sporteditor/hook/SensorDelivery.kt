package io.github.uuapi.sporteditor.hook

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.uuapi.sporteditor.core.DeliveryMode
import io.github.uuapi.sporteditor.core.ImuSynth
import io.github.uuapi.sporteditor.core.SimulateMode
import io.github.uuapi.sporteditor.core.StepConfig
import io.github.uuapi.sporteditor.core.StepEngine
import io.github.uuapi.sporteditor.module.ModuleLog
import java.lang.reflect.Constructor
import java.util.Calendar
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Owns the listener registry and the synthetic event stream for [DeliveryMode.REPLACE] (T2/T5).
 *
 * - Listeners are tracked per Sensor **instance** (not per type) so `unregisterListener(listener,
 *   sensor)` follows the framework semantics.
 * - A listener registered for both STEP_COUNTER and STEP_DETECTOR receives one event per step,
 *   preferring the counter payload (cumulative value) over the detector payload (1.0).
 * - Synthetic events are built through the hidden `SensorEvent(int)` constructor and delivered on
 *   the listener's registered Handler (main looper by default); failures are isolated per listener.
 */
internal class StepDelivery(
    private val packageName: String,
    private val configProvider: () -> StepConfig,
) {
    private class Subscription(val listener: SensorEventListener, val sensor: Sensor, val handler: Handler?)

    private val byListener: MutableMap<SensorEventListener, MutableList<Subscription>> =
        Collections.synchronizedMap(IdentityHashMap())

    private val mainHandler = Handler(Looper.getMainLooper())
    private val eventCtor: Constructor<SensorEvent>? = runCatching {
        SensorEvent::class.java.getDeclaredConstructor(Int::class.javaPrimitiveType).apply { isAccessible = true }
    }.getOrNull()

    private val scheduled = AtomicBoolean(false)
    private var syntheticSteps = 0L
    private var counterBaseline: Long? = null

    private val tick = object : Runnable {
        override fun run() {
            scheduled.set(false)
            val cfg = runCatching { configProvider() }.getOrNull()
            if (cfg != null && hasListeners()) {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                if (cfg.delivery == DeliveryMode.REPLACE && StepEngine.isActive(cfg, hour)) {
                    val cadence = if (cfg.cadence > 0) cfg.cadence else DEFAULT_CADENCE
                    val interval = (60_000L / cadence).coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
                    syntheticSteps++
                    deliverStep()
                    if (cfg.simulate != SimulateMode.OFF) deliverImu(cadence)
                    schedule(interval)
                    return
                }
            }
            schedule(IDLE_INTERVAL_MS)
        }
    }

    fun register(listener: SensorEventListener, sensor: Sensor, handler: Handler?) {
        if (eventCtor == null) {
            ModuleLog.w(SCOPE, "$packageName: SensorEvent(int) unavailable; synthetic delivery disabled")
            return
        }
        synchronized(byListener) {
            val list = byListener.getOrPut(listener) { ArrayList() }
            if (list.none { it.sensor === sensor }) list.add(Subscription(listener, sensor, handler))
        }
        schedule(0L)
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
        if (counterBaseline == null) counterBaseline = raw.toLong().coerceAtLeast(0L)
    }

    fun hasListeners(): Boolean = synchronized(byListener) { byListener.isNotEmpty() }

    private fun schedule(delayMs: Long) {
        if (scheduled.compareAndSet(false, true)) mainHandler.postDelayed(tick, delayMs)
    }

    private fun deliverStep() {
        val snapshot: List<Subscription>
        synchronized(byListener) { snapshot = byListener.values.flatten() }
        if (snapshot.isEmpty()) return

        // One payload per listener: counter wins over detector so a listener registered for both
        // never receives two events for the same step.
        val payloadByListener = IdentityHashMap<SensorEventListener, Subscription>()
        for (sub in snapshot) {
            val existing = payloadByListener[sub.listener]
            if (existing == null ||
                (existing.sensor.type != Sensor.TYPE_STEP_COUNTER && sub.sensor.type == Sensor.TYPE_STEP_COUNTER)
            ) {
                payloadByListener[sub.listener] = sub
            }
        }
        val now = SystemClock.elapsedRealtimeNanos()
        val counter = (counterBaseline ?: 0L) + syntheticSteps
        for (sub in payloadByListener.values) {
            val values = if (sub.sensor.type == Sensor.TYPE_STEP_COUNTER) {
                floatArrayOf(counter.toFloat())
            } else {
                floatArrayOf(1f)
            }
            postEvent(sub, now, 3, values)
        }
    }

    private fun deliverImu(cadence: Int) {
        val snapshot: List<Subscription>
        synchronized(byListener) { snapshot = byListener.values.flatten() }
        val now = SystemClock.elapsedRealtimeNanos()
        for (sub in snapshot) {
            when (sub.sensor.type) {
                Sensor.TYPE_ACCELEROMETER -> postEvent(sub, now, 3, ImuSynth.accel(now, cadence))
                Sensor.TYPE_GYROSCOPE -> postEvent(sub, now, 3, ImuSynth.gyro(now, cadence))
                Sensor.TYPE_ROTATION_VECTOR -> postEvent(sub, now, 3, ImuSynth.rotationVector(now, cadence))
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
        const val IDLE_INTERVAL_MS = 250L
        const val MIN_INTERVAL_MS = 100L
        const val MAX_INTERVAL_MS = 2_000L
    }
}
