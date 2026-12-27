package com.example.cache.eviction

import com.example.cache.core.EvictionPolicy

class LruEvictionPolicy<K> : EvictionPolicy<K> {

    private val accessOrder = LinkedHashMap<K, Unit>(
        16,
        0.75f,
        true
    )

    override fun recordAccess(key: K) {
        accessOrder[key]
    }

    override fun recordInsertion(key: K) {
        accessOrder[key] = Unit
    }

    override fun recordRemoval(key: K) {
        accessOrder.remove(key)
    }

    override fun selectVictim(): K? {
        return accessOrder.keys.firstOrNull()
    }
}