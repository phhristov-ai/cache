
package com.example.cache.storage

import com.example.cache.core.Cache
import com.example.cache.core.CacheEntry
import com.example.cache.core.CacheKey
import com.example.cache.core.CacheStats
import com.example.cache.core.EvictionPolicy
import com.example.cache.eviction.LruEvictionPolicy
import com.example.cache.expiration.ExpirationManager
import com.example.cache.expiration.ExpirationScheduler
import com.example.cache.migration.CacheEntryTransfer
import com.example.cache.migration.CacheMigrationStore
import com.example.cache.persistence.CacheEntrySnapshot
import com.example.cache.persistence.CacheSnapshot
import com.example.cache.persistence.SnapshotManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.util.HashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class InMemoryCache(
    private val maxSize: Int,
    private val evictionPolicy: EvictionPolicy<CacheKey> = LruEvictionPolicy(),
    private val expirationManager: ExpirationManager<CacheKey> =
        ExpirationManager(),
    private val snapshotManager: SnapshotManager? = null,
    cleanupIntervalMillis: Long = 1_000
) : Cache, AutoCloseable, CacheMigrationStore {
    private val lock = ReentrantLock()

    private val storage = HashMap<CacheKey, CacheEntry>()

    private var hits = 0L
    private var misses = 0L
    private var evictions = 0L

    private val expirationScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val expirationScheduler = ExpirationScheduler(
        scope = expirationScope,
        intervalMillis = cleanupIntervalMillis,
        cleanup = ::cleanupExpiredEntries
    )

    init {
        require(maxSize > 0) {
            "Maximum cache size must be greater than zero"
        }

        expirationScheduler.start()
    }

    private fun cleanupExpiredEntries() = lock.withLock {
        removeExpiredEntriesInternal()
    }

    override fun close() {
        expirationScheduler.stop()
        expirationScope.cancel()
    }

    override fun put(
        key: CacheKey,
        value: String,
        ttlMillis: Long?
    ) = lock.withLock {

        require(ttlMillis == null || ttlMillis >= 0) {
            "TTL cannot be negative"
        }

        // A zero TTL means the key should not be stored.
        if (ttlMillis == 0L) {
            storage.remove(key)
            evictionPolicy.recordRemoval(key)
            return@withLock
        }

        // Convert TTL into nanoseconds safely.
        val expiresAt = ttlMillis?.let {
            require(it <= Long.MAX_VALUE / 1_000_000) {
                "TTL is too large"
            }

            System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(it)
        }

        // Remove expired entries before checking capacity.
        removeExpiredEntriesInternal()

        val isNewKey = !storage.containsKey(key)

        // Evict only when inserting a new key into a full cache.
        if (isNewKey && storage.size >= maxSize) {
            val victim = evictionPolicy.selectVictim()
                ?: error("Storage and eviction policy are inconsistent")

            storage.remove(victim)
            evictionPolicy.recordRemoval(victim)

            evictions++
        }

        storage[key] = CacheEntry(value, expiresAt)

        // Also updates access order when overwriting an existing key.
        evictionPolicy.recordInsertion(key)
    }

    override fun get(key: CacheKey): String? = lock.withLock {
        val entry = getValidEntry(key)

        if (entry == null) {
            misses++
            return@withLock null
        }

        hits++
        evictionPolicy.recordAccess(key)

        entry.value
    }

    override fun delete(key: CacheKey): Boolean = lock.withLock {
        val removed = storage.remove(key) != null

        evictionPolicy.recordRemoval(key)

        removed
    }

    override fun exists(key: CacheKey): Boolean = lock.withLock {
        val exists = getValidEntry(key) != null

        if (exists) {
            evictionPolicy.recordAccess(key)
        }

        exists
    }

    override fun stats(): CacheStats = lock.withLock {
        CacheStats(
            hits = hits,
            misses = misses,
            evictions = evictions,
            size = storage.size
        )
    }

    fun saveSnapshot() {
        val manager = requireNotNull(snapshotManager) {
            "Persistence is not configured"
        }

        val snapshot = lock.withLock {
            removeExpiredEntriesInternal()

            val now = System.nanoTime()

            val entries = storage.map { (key, entry) ->
                val remainingTtl = entry.expiresAt?.let {
                    TimeUnit.NANOSECONDS
                        .toMillis(it - now)
                        .coerceAtLeast(0)
                }

                CacheEntrySnapshot(
                    key = key.value,
                    value = entry.value,
                    remainingTtlMillis = remainingTtl
                )
            }

            CacheSnapshot(
                createdAtMillis = System.currentTimeMillis(),
                entries = entries
            )
        }

        // Disk I/O happens outside the cache lock.
        manager.save(snapshot)
    }

    fun restoreSnapshot() {
        val manager = requireNotNull(snapshotManager) {
            "Persistence is not configured"
        }

        val snapshot = manager.load() ?: return

        val elapsedMillis = (
                System.currentTimeMillis() - snapshot.createdAtMillis
                ).coerceAtLeast(0)

        val restoredEntries = snapshot.entries.mapNotNull { entry ->
            val remainingTtl = entry.remainingTtlMillis

            val adjustedTtl = remainingTtl?.minus(elapsedMillis)

            // Skip entries that expired while the application was offline.
            if (adjustedTtl != null && adjustedTtl <= 0) {
                return@mapNotNull null
            }

            if (adjustedTtl != null) {
                require(adjustedTtl <= Long.MAX_VALUE / 1_000_000) {
                    "TTL is too large for key: ${entry.key}"
                }
            }

            val expiresAt = adjustedTtl?.let {
                System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(it)
            }

            CacheKey(entry.key) to CacheEntry(
                value = entry.value,
                expiresAt = expiresAt
            )
        }

        // Validate before modifying the existing cache.
        require(restoredEntries.size <= maxSize) {
            "Snapshot contains more entries than the cache capacity"
        }

        require(restoredEntries.map { it.first }.toSet().size ==
                restoredEntries.size) {
            "Snapshot contains duplicate keys"
        }

        lock.withLock {
            // Remove old eviction metadata.
            storage.keys.toList().forEach(evictionPolicy::recordRemoval)

            storage.clear()

            // Restore entries and rebuild eviction metadata.
            restoredEntries.forEach { (key, entry) ->
                storage[key] = entry
                evictionPolicy.recordInsertion(key)
            }
        }
    }

    override fun exportEntries(
        afterKey: String?,
        limit: Int
    ): List<CacheEntryTransfer> = lock.withLock {

        require(limit > 0) {
            "Batch size must be positive"
        }

        removeExpiredEntriesInternal()

        val now = System.nanoTime()

        storage.entries
            .asSequence()
            .filter { (key, _) ->
                afterKey == null || key.value > afterKey
            }
            .sortedBy { it.key.value }
            .take(limit)
            .mapNotNull { (key, entry) ->

                val remainingTtl = entry.expiresAt?.let {
                    val remainingNanos = it - now

                    if (remainingNanos <= 0) {
                        return@mapNotNull null
                    }

                    1 + (remainingNanos - 1) / 1_000_000
                }

                CacheEntryTransfer(
                    key = key.value,
                    value = entry.value,
                    remainingTtlMillis = remainingTtl
                )
            }
            .toList()
    }

    override fun importEntries(entries: List<CacheEntryTransfer>) {
        entries.forEach { entry ->
            put(
                key = CacheKey(entry.key),
                value = entry.value,
                ttlMillis = entry.remainingTtlMillis
            )
        }
    }

    private fun getValidEntry(key: CacheKey): CacheEntry? {
        val entry = storage[key] ?: return null

        if (expirationManager.isExpired(entry)) {
            removeEntry(key)
            return null
        }

        return entry
    }

    private fun removeEntry(key: CacheKey) {
        storage.remove(key)
        evictionPolicy.recordRemoval(key)
    }

    private fun removeExpiredEntriesInternal() {
        val expiredKeys = expirationManager.findExpiredEntries(storage)

        expiredKeys.forEach(::removeEntry)
    }
}
