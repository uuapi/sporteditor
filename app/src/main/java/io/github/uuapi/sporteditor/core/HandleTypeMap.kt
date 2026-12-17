package io.github.uuapi.sporteditor.core

/**
 * Pure handle → sensor-type map used by the hook side (T1). Thread-safe so it can be updated
 * from the registration hook thread and read from the sensor dispatch thread.
 */
class HandleTypeMap {
    private val map = java.util.concurrent.ConcurrentHashMap<Int, Int>()

    fun put(handle: Int, type: Int) {
        if (handle >= 0 && type > 0) map[handle] = type
    }

    fun get(handle: Int): Int? = map[handle]

    fun size(): Int = map.size

    fun clear() = map.clear()

    /** Snapshot for hot-reload / diagnostics. */
    fun snapshot(): Map<Int, Int> = HashMap(map)
}
