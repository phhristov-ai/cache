
package com.example.cache.eviction

import com.example.cache.core.EvictionPolicy

class LfuEvictionPolicy<K> : EvictionPolicy<K> {

    private val frequencies = HashMap<K, Int>()

    private val accessOrder = HashMap<Int, LinkedHashSet<K>>()

    private var minFrequency = 0

    override fun recordAccess(key: K) {
        val currentFrequency = frequencies[key] ?: return

        val currentBucket = accessOrder[currentFrequency] ?: return

        currentBucket.remove(key)

        if (currentBucket.isEmpty()) {
            accessOrder.remove(currentFrequency)

            if (minFrequency == currentFrequency) {
                minFrequency = accessOrder.keys.minOrNull() ?: 0
            }
        }

        val newFrequency = currentFrequency + 1

        frequencies[key] = newFrequency

        accessOrder
            .getOrPut(newFrequency) { LinkedHashSet() }
            .add(key)

        if (minFrequency == 0) {
            minFrequency = newFrequency
        }
    }

    override fun recordInsertion(key: K) {
        if (frequencies.containsKey(key)) {
            recordAccess(key)
            return
        }

        frequencies[key] = 1

        accessOrder
            .getOrPut(1) { LinkedHashSet() }
            .add(key)

        minFrequency = 1
    }

    override fun recordRemoval(key: K) {
        val frequency = frequencies.remove(key) ?: return

        val bucket = accessOrder[frequency] ?: return

        bucket.remove(key)

        if (bucket.isEmpty()) {
            accessOrder.remove(frequency)

            if (frequency == minFrequency) {
                minFrequency = accessOrder.keys.minOrNull() ?: 0
            }
        }
    }

    override fun selectVictim(): K? {
        return accessOrder[minFrequency]?.firstOrNull()
    }
}
