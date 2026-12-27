
package com.example.cache.expiration

import com.example.cache.core.CacheEntry

class ExpirationManager<K> {

    fun isExpired(entry: CacheEntry): Boolean {
        return entry.expiresAt?.let {
            System.nanoTime() - it >= 0
        } ?: false
    }

    fun findExpiredEntries(
        entries: Map<K, CacheEntry>
    ): List<K> {
        return entries
            .filterValues(::isExpired)
            .keys
            .toList()
    }
}
