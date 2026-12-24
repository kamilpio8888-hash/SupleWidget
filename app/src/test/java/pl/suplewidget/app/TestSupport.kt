package pl.suplewidget.app

import android.content.ContextWrapper
import android.content.SharedPreferences

/**
 * Lekka implementacja SharedPreferences w pamieci do testow jednostkowych JVM
 * (bez koniecznosci uruchamiania emulatora ani Robolectric).
 */
internal class InMemorySharedPreferences : SharedPreferences {
    private val data = LinkedHashMap<String, Any>()

    override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)

    override fun getString(key: String?, defValue: String?): String? {
        if (key == null) return defValue
        return data[key] as? String ?: defValue
    }

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
        if (key == null) return defValues
        val stored = data[key] as? Set<String> ?: return defValues
        return LinkedHashSet(stored)
    }

    override fun getInt(key: String?, defValue: Int): Int {
        if (key == null) return defValue
        return data[key] as? Int ?: defValue
    }

    override fun getLong(key: String?, defValue: Long): Long {
        if (key == null) return defValue
        return data[key] as? Long ?: defValue
    }

    override fun getFloat(key: String?, defValue: Float): Float {
        if (key == null) return defValue
        return data[key] as? Float ?: defValue
    }

    override fun getBoolean(key: String?, defValue: Boolean): Boolean {
        if (key == null) return defValue
        return data[key] as? Boolean ?: defValue
    }

    override fun contains(key: String?): Boolean = key != null && data.containsKey(key)

    override fun edit(): SharedPreferences.Editor = EditorImpl()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?
    ) = Unit

    private inner class EditorImpl : SharedPreferences.Editor {
        private var clearRequested = false
        private val removals = LinkedHashSet<String>()
        private val updates = LinkedHashMap<String, Any>()

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
            if (key == null) return@apply
            if (value == null) {
                removals.add(key)
                updates.remove(key)
            } else {
                removals.remove(key)
                updates[key] = value
            }
        }

        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
            if (key == null) return@apply
            if (values == null) {
                removals.add(key)
                updates.remove(key)
            } else {
                removals.remove(key)
                updates[key] = LinkedHashSet(values)
            }
        }

        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
            if (key == null) return@apply
            removals.remove(key)
            updates[key] = value
        }

        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
            if (key == null) return@apply
            removals.remove(key)
            updates[key] = value
        }

        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
            if (key == null) return@apply
            removals.remove(key)
            updates[key] = value
        }

        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
            if (key == null) return@apply
            removals.remove(key)
            updates[key] = value
        }

        override fun remove(key: String?): SharedPreferences.Editor = apply {
            if (key == null) return@apply
            removals.add(key)
            updates.remove(key)
        }

        override fun clear(): SharedPreferences.Editor = apply {
            clearRequested = true
            removals.clear()
            updates.clear()
        }

        override fun commit(): Boolean {
            apply()
            return true
        }

        override fun apply() {
            if (clearRequested) {
                data.clear()
            }
            removals.forEach { data.remove(it) }
            data.putAll(updates)
        }
    }
}

internal class FakePrefsContext(
    private val prefs: InMemorySharedPreferences = InMemorySharedPreferences()
) : ContextWrapper(null) {
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
}
