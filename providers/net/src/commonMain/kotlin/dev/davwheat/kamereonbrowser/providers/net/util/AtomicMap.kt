package dev.davwheat.kamereonbrowser.providers.net.util

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/** A thread-safe map for few entries and rare writes: each write swaps in a new immutable map. */
@OptIn(ExperimentalAtomicApi::class)
public class AtomicMap<K, V> {
    private val map = AtomicReference(emptyMap<K, V>())

    public operator fun get(key: K): V? = map.load()[key]

    public operator fun set(key: K, value: V) {
        update { it + (key to value) }
    }

    /** Like `ConcurrentMap.getOrPut`: [create] can run more than once under contention, but one value wins. */
    public fun getOrPut(key: K, create: () -> V): V {
        map.load()[key]?.let { return it }
        val created = create()
        while (true) {
            val current = map.load()
            current[key]?.let { return it }
            if (map.compareAndSet(current, current + (key to created))) return created
        }
    }

    public fun removeAll(keys: Collection<K>) {
        update { it - keys.toSet() }
    }

    public fun clear() {
        map.store(emptyMap())
    }

    private inline fun update(transform: (Map<K, V>) -> Map<K, V>) {
        while (true) {
            val current = map.load()
            if (map.compareAndSet(current, transform(current))) return
        }
    }
}
