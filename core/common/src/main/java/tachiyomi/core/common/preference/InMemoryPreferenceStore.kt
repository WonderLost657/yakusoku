package tachiyomi.core.common.preference

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/**
 * Local-copy implementation of PreferenceStore mostly for test and preview purposes
 */
class InMemoryPreferenceStore(
    initialPreferences: Sequence<InMemoryPreference<*>> = sequenceOf(),
) : PreferenceStore {

    private val preferences: MutableMap<String, Preference<*>> =
        initialPreferences.associateBy { it.key() }.toMutableMap()

    @Suppress("UNCHECKED_CAST")
    override fun getString(key: String, defaultValue: String): Preference<String> {
        return preferences.getOrPut(key) {
            InMemoryPreference(key, null, defaultValue)
        } as Preference<String>
    }

    @Suppress("UNCHECKED_CAST")
    override fun getLong(key: String, defaultValue: Long): Preference<Long> {
        return preferences.getOrPut(key) {
            InMemoryPreference(key, null, defaultValue)
        } as Preference<Long>
    }

    @Suppress("UNCHECKED_CAST")
    override fun getInt(key: String, defaultValue: Int): Preference<Int> {
        return preferences.getOrPut(key) {
            InMemoryPreference(key, null, defaultValue)
        } as Preference<Int>
    }

    @Suppress("UNCHECKED_CAST")
    override fun getFloat(key: String, defaultValue: Float): Preference<Float> {
        return preferences.getOrPut(key) {
            InMemoryPreference(key, null, defaultValue)
        } as Preference<Float>
    }

    @Suppress("UNCHECKED_CAST")
    override fun getBoolean(key: String, defaultValue: Boolean): Preference<Boolean> {
        return preferences.getOrPut(key) {
            InMemoryPreference(key, null, defaultValue)
        } as Preference<Boolean>
    }

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defaultValue: Set<String>): Preference<Set<String>> {
        return preferences.getOrPut(key) {
            InMemoryPreference(key, null, defaultValue)
        } as Preference<Set<String>>
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T> getObject(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): Preference<T> {
        return preferences.getOrPut(key) {
            InMemoryPreference(key, null, defaultValue)
        } as Preference<T>
    }

    override fun getAll(): Map<String, *> {
        return preferences
    }

    class InMemoryPreference<T>(
        private val key: String,
        private var data: T?,
        private val defaultValue: T,
    ) : Preference<T> {
        private val sharedFlow = kotlinx.coroutines.flow.MutableSharedFlow<T>(replay = 1).apply {
            tryEmit(data ?: defaultValue)
        }

        override fun key(): String = key

        override fun get(): T = data ?: defaultValue()

        override fun isSet(): Boolean = data != null

        override fun delete() {
            data = null
            sharedFlow.tryEmit(defaultValue())
        }

        override fun defaultValue(): T = defaultValue

        override fun changes(): Flow<T> = sharedFlow

        override fun stateIn(scope: CoroutineScope): StateFlow<T> {
            return changes().stateIn(scope, SharingStarted.Eagerly, get())
        }

        override fun set(value: T) {
            data = value
            sharedFlow.tryEmit(value)
        }
    }
}
