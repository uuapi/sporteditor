package io.github.uuapi.sporteditor

import android.content.SharedPreferences

/** Minimal in-memory [SharedPreferences] for JVM tests of the config codecs and repository. */
class FakeSharedPreferences : SharedPreferences {
    private val data = HashMap<String, Any?>()

    fun raw(): Map<String, Any?> = data.toMap()

    override fun getAll(): MutableMap<String, *> = HashMap(data)

    override fun getString(key: String?, defValue: String?): String? = data[key] as? String ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (data[key] as? Set<String>)?.toMutableSet() ?: defValues

    override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue

    override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue

    override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue

    override fun getBoolean(key: String?, defValue: Boolean): Boolean = data[key] as? Boolean ?: defValue

    override fun contains(key: String?): Boolean = data.containsKey(key)

    override fun edit(): SharedPreferences.Editor = FakeEditor(data)

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    private class FakeEditor(private val target: HashMap<String, Any?>) : SharedPreferences.Editor {
        private val pending = LinkedHashMap<String, Any?>()
        private val removals = HashSet<String>()
        private var clearAll = false

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply { pending[key!!] = value }

        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor =
            apply { pending[key!!] = values?.toSet() }

        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply { pending[key!!] = value }

        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply { pending[key!!] = value }

        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply { pending[key!!] = value }

        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply { pending[key!!] = value }

        override fun remove(key: String?): SharedPreferences.Editor = apply { removals += key!! }

        override fun clear(): SharedPreferences.Editor = apply { clearAll = true }

        override fun commit(): Boolean {
            if (clearAll) target.clear()
            removals.forEach { target.remove(it) }
            target.putAll(pending)
            return true
        }

        override fun apply() {
            commit()
        }
    }
}
