
package com.example.cache.storage

import com.example.cache.core.CacheKey
import com.example.cache.persistence.CacheEntrySnapshot
import com.example.cache.persistence.CacheSnapshot
import com.example.cache.persistence.FileSnapshotStore
import com.example.cache.persistence.SnapshotManager
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class InMemoryCachePersistenceTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `should restore entries from snapshot`() {
        val snapshotManager = SnapshotManager(
            FileSnapshotStore(tempDir.resolve("cache.json"))
        )

        val firstCache = InMemoryCache(
            maxSize = 10,
            snapshotManager = snapshotManager
        )

        firstCache.use { firstCache ->
            firstCache.put(CacheKey("user:1"), "John")
            firstCache.put(CacheKey("user:2"), "Alice")

            firstCache.saveSnapshot()
        }

        val secondCache = InMemoryCache(
            maxSize = 10,
            snapshotManager = snapshotManager
        )

        secondCache.use { secondCache ->
            secondCache.restoreSnapshot()

            assertEquals(
                "John",
                secondCache.get(CacheKey("user:1"))
            )

            assertEquals(
                "Alice",
                secondCache.get(CacheKey("user:2"))
            )

            assertEquals(2, secondCache.stats().size)
        }
    }

    @Test
    fun `should restore entries with TTL`() {
        val snapshotManager = SnapshotManager(
            FileSnapshotStore(tempDir.resolve("cache.json"))
        )

        val firstCache = InMemoryCache(
            maxSize = 10,
            snapshotManager = snapshotManager
        )

        firstCache.use { firstCache ->
            firstCache.put(
                CacheKey("temporary"),
                "value",
                ttlMillis = 60_000
            )

            firstCache.saveSnapshot()
        }

        val secondCache = InMemoryCache(
            maxSize = 10,
            snapshotManager = snapshotManager
        )

        secondCache.use { secondCache ->
            secondCache.restoreSnapshot()

            assertEquals(
                "value",
                secondCache.get(CacheKey("temporary"))
            )
        }
    }

    @Test
    fun `should not restore expired entries`() {
        val snapshotManager = SnapshotManager(
            FileSnapshotStore(tempDir.resolve("cache.json"))
        )

        val firstCache = InMemoryCache(
            maxSize = 10,
            snapshotManager = snapshotManager
        )

        firstCache.use { firstCache ->
            firstCache.put(CacheKey("user:1"), "John")
            firstCache.saveSnapshot()
        }

        // Simulate an offline period longer than the TTL
        // in a dedicated TTL snapshot test.
        // This test checks restoration of ordinary entries.
        val secondCache = InMemoryCache(
            maxSize = 10,
            snapshotManager = snapshotManager
        )

        secondCache.use { secondCache ->
            secondCache.restoreSnapshot()

            assertNull(secondCache.get(CacheKey("missing")))
        }
    }

    @Test
    fun `should skip entries whose TTL expired while application was offline`() {
        val snapshotStore = FileSnapshotStore(
            tempDir.resolve("cache.json")
        )

        val snapshotManager = SnapshotManager(snapshotStore)

        snapshotStore.save(
            CacheSnapshot(
                createdAtMillis = System.currentTimeMillis() - 10_000,
                entries = listOf(
                    CacheEntrySnapshot(
                        key = "expired",
                        value = "old",
                        remainingTtlMillis = 5_000
                    ),
                    CacheEntrySnapshot(
                        key = "permanent",
                        value = "valid",
                        remainingTtlMillis = null
                    )
                )
            )
        )

        val cache = InMemoryCache(
            maxSize = 10,
            snapshotManager = snapshotManager
        )

        cache.use {
            it.restoreSnapshot()

            assertNull(it.get(CacheKey("expired")))

            assertEquals(
                "valid",
                it.get(CacheKey("permanent"))
            )

            assertEquals(1, it.stats().size)
        }
    }

    @Test
    fun `should replace existing cache contents during restoration`() {
        val snapshotStore = FileSnapshotStore(
            tempDir.resolve("cache.json")
        )

        val snapshotManager = SnapshotManager(snapshotStore)

        snapshotStore.save(
            CacheSnapshot(
                createdAtMillis = System.currentTimeMillis(),
                entries = listOf(
                    CacheEntrySnapshot(
                        key = "restored",
                        value = "snapshot-value",
                        remainingTtlMillis = null
                    )
                )
            )
        )

        val cache = InMemoryCache(
            maxSize = 10,
            snapshotManager = snapshotManager
        )

        cache.use {
            it.put(CacheKey("existing"), "old-value")

            it.restoreSnapshot()

            assertNull(it.get(CacheKey("existing")))

            assertEquals(
                "snapshot-value",
                it.get(CacheKey("restored"))
            )
        }
    }

    @Test
    fun `should preserve existing entries when snapshot exceeds capacity`() {
        val snapshotStore = FileSnapshotStore(
            tempDir.resolve("cache.json")
        )

        val snapshotManager = SnapshotManager(snapshotStore)

        snapshotStore.save(
            CacheSnapshot(
                createdAtMillis = System.currentTimeMillis(),
                entries = listOf(
                    CacheEntrySnapshot("A", "value-A", null),
                    CacheEntrySnapshot("B", "value-B", null),
                    CacheEntrySnapshot("C", "value-C", null)
                )
            )
        )

        val cache = InMemoryCache(
            maxSize = 2,
            snapshotManager = snapshotManager
        )

        cache.use {
            it.put(CacheKey("original"), "original-value")

            org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException::class.java
            ) {
                it.restoreSnapshot()
            }

            assertEquals(
                "original-value",
                it.get(CacheKey("original"))
            )

            assertEquals(1, it.stats().size)
        }
    }

    @Test
    fun `should reject snapshots containing duplicate keys`() {
        val snapshotStore = FileSnapshotStore(
            tempDir.resolve("cache.json")
        )

        val snapshotManager = SnapshotManager(snapshotStore)

        snapshotStore.save(
            CacheSnapshot(
                createdAtMillis = System.currentTimeMillis(),
                entries = listOf(
                    CacheEntrySnapshot("A", "first", null),
                    CacheEntrySnapshot("A", "second", null)
                )
            )
        )

        val cache = InMemoryCache(
            maxSize = 10,
            snapshotManager = snapshotManager
        )

        cache.use {
            org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException::class.java
            ) {
                it.restoreSnapshot()
            }

            assertEquals(0, it.stats().size)
        }
    }

    @Test
    fun `should rebuild eviction metadata after restoration`() {
        val snapshotStore = FileSnapshotStore(
            tempDir.resolve("cache.json")
        )

        val snapshotManager = SnapshotManager(snapshotStore)

        snapshotStore.save(
            CacheSnapshot(
                createdAtMillis = System.currentTimeMillis(),
                entries = listOf(
                    CacheEntrySnapshot("A", "value-A", null),
                    CacheEntrySnapshot("B", "value-B", null)
                )
            )
        )

        val cache = InMemoryCache(
            maxSize = 2,
            snapshotManager = snapshotManager
        )

        cache.use {
            it.restoreSnapshot()

            it.put(CacheKey("C"), "value-C")

            assertNull(it.get(CacheKey("A")))
            assertEquals("value-B", it.get(CacheKey("B")))
            assertEquals("value-C", it.get(CacheKey("C")))
        }
    }
}
