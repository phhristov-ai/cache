
package com.example.cache.storage

import com.example.cache.core.CacheKey
import com.example.cache.eviction.LfuEvictionPolicy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class InMemoryCacheTest {

    private lateinit var cache: InMemoryCache

    @BeforeEach
    fun setUp() {
        cache = InMemoryCache(maxSize = 100)
    }

    @AfterEach
    fun tearDown() {
        cache.close()
    }

    @Test
    fun `put and get should return stored value`() {
        val key = CacheKey("user:123")

        cache.put(key, "John")

        assertEquals("John", cache.get(key))
    }

    @Test
    fun `get should return null for missing key`() {
        val key = CacheKey("missing")

        assertNull(cache.get(key))
    }

    @Test
    fun `delete should return true for existing key`() {
        val key = CacheKey("user:123")
        cache.put(key, "John")

        val result = cache.delete(key)

        assertTrue(result)
        assertNull(cache.get(key))
    }

    @Test
    fun `delete should return false for missing key`() {
        val result = cache.delete(CacheKey("missing"))

        assertFalse(result)
    }

    @Test
    fun `exists should return true for existing key`() {
        val key = CacheKey("user:123")
        cache.put(key, "John")

        assertTrue(cache.exists(key))
    }

    @Test
    fun `exists should return false for missing key`() {
        assertFalse(cache.exists(CacheKey("missing")))
    }

    @Test
    fun `expired entry should return null`() {
        val key = CacheKey("user:123")

        cache.put(
            key = key,
            value = "John",
            ttlMillis = 50
        )

        Thread.sleep(100)

        assertNull(cache.get(key))
    }

    @Test
    fun `expired entry should not exist`() {
        val key = CacheKey("user:123")

        cache.put(
            key = key,
            value = "John",
            ttlMillis = 50
        )

        Thread.sleep(100)

        assertFalse(cache.exists(key))
    }

    @Test
    fun `negative TTL should throw IllegalArgumentException`() {
        assertThrows<IllegalArgumentException> {
            cache.put(
                key = CacheKey("user:123"),
                value = "John",
                ttlMillis = -100
            )
        }
    }

    @Test
    fun `put should overwrite existing key`() {
        val key = CacheKey("user:123")

        cache.put(key, "John")
        cache.put(key, "Jane")

        assertEquals("Jane", cache.get(key))
    }


    @Test
    fun `cache should evict least recently used entry when full`() {
        val cache = InMemoryCache(maxSize = 3)

        cache.put(CacheKey("A"), "10")
        cache.put(CacheKey("B"), "20")
        cache.put(CacheKey("C"), "30")

        cache.get(CacheKey("A"))

        cache.put(CacheKey("D"), "40")

        assertNull(cache.get(CacheKey("B")))
        assertEquals("10", cache.get(CacheKey("A")))
        assertEquals("30", cache.get(CacheKey("C")))
        assertEquals("40", cache.get(CacheKey("D")))
    }

    @Test
    fun `updating existing key should not evict another entry`() {
        val cache = InMemoryCache(maxSize = 3)

        cache.put(CacheKey("A"), "10")
        cache.put(CacheKey("B"), "20")
        cache.put(CacheKey("C"), "30")

        cache.put(CacheKey("A"), "100")

        assertEquals("100", cache.get(CacheKey("A")))
        assertTrue(cache.exists(CacheKey("B")))
        assertTrue(cache.exists(CacheKey("C")))
    }

    @Test
    fun `expired entries should be removed before eviction`() {
        val cache = InMemoryCache(maxSize = 2)

        cache.put(CacheKey("A"), "10", ttlMillis = 50)
        cache.put(CacheKey("B"), "20")

        Thread.sleep(100)

        cache.put(CacheKey("C"), "30")

        assertNull(cache.get(CacheKey("A")))
        assertEquals("20", cache.get(CacheKey("B")))
        assertEquals("30", cache.get(CacheKey("C")))
    }

    @Test
    fun `zero TTL should immediately remove the key`() {
        val cache = InMemoryCache(maxSize = 3)

        cache.put(CacheKey("A"), "10")
        cache.put(CacheKey("A"), "20", ttlMillis = 0)

        assertNull(cache.get(CacheKey("A")))
        assertFalse(cache.exists(CacheKey("A")))
    }

    @Test
    fun `cache should never exceed maximum capacity under concurrent writes`() {
        val cache = InMemoryCache(maxSize = 10)

        val executor = java.util.concurrent.Executors.newFixedThreadPool(8)

        try {
            val tasks = (1..1000).map { number ->
                java.util.concurrent.Callable {
                    cache.put(
                        CacheKey("key:$number"),
                        "value:$number"
                    )
                }
            }

            executor.invokeAll(tasks)

            val existingEntries = (1..1000).count { number ->
                cache.exists(CacheKey("key:$number"))
            }

            assertTrue(existingEntries <= 10)
        } finally {
            executor.shutdown()
        }
    }

    @Test
    fun `should record cache hits and misses`() {
        val cache = InMemoryCache(maxSize = 2)

        val key = CacheKey("user:1")

        cache.put(key, "John")

        cache.get(key)
        cache.get(CacheKey("user:2"))

        val stats = cache.stats()

        assertEquals(1L, stats.hits)
        assertEquals(1L, stats.misses)
        assertEquals(0L, stats.evictions)
        assertEquals(1, stats.size)
    }

    @Test
    fun `should record evictions`() {
        val cache = InMemoryCache(maxSize = 2)

        cache.put(CacheKey("1"), "A")
        cache.put(CacheKey("2"), "B")
        cache.put(CacheKey("3"), "C")

        val stats = cache.stats()

        assertEquals(1L, stats.evictions)
        assertEquals(2, stats.size)
    }

    @Test
    fun `should calculate hit rate`() {
        val cache = InMemoryCache(maxSize = 2)

        cache.put(CacheKey("1"), "A")

        cache.get(CacheKey("1"))
        cache.get(CacheKey("2"))
        cache.get(CacheKey("1"))

        assertEquals(2L, cache.stats().hits)
        assertEquals(1L, cache.stats().misses)
        assertEquals(2.0 / 3.0, cache.stats().hitRate)
    }

    @Test
    fun `should evict least frequently used entry`() {
        val cache = InMemoryCache(
            maxSize = 2,
            evictionPolicy = LfuEvictionPolicy()
        )

        val a = CacheKey("A")
        val b = CacheKey("B")
        val c = CacheKey("C")

        cache.put(a, "value-A")
        cache.put(b, "value-B")

        cache.get(a)
        cache.get(a)

        cache.put(c, "value-C")

        assertEquals("value-A", cache.get(a))
        assertNull(cache.get(b))
        assertEquals("value-C", cache.get(c))
    }

    @Test
    fun `should automatically remove expired entries`() {
        val cache = InMemoryCache(
            maxSize = 10,
            cleanupIntervalMillis = 50
        )

        cache.use { cache ->
            val key = CacheKey("test")

            cache.put(
                key = key,
                value = "value",
                ttlMillis = 100
            )

            assertEquals("value", cache.get(key))

            Thread.sleep(250)

            assertNull(cache.get(key))

            assertEquals(0, cache.stats().size)
        }
    }
}
