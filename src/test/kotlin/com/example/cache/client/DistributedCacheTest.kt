package com.example.cache.client

import com.example.cache.core.CacheKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertNull
import java.util.concurrent.Executors

class DistributedCacheTest {

    @Test
    fun `should PUT and GET values across distributed nodes`() {
        DistributedCacheTestFixture().use { fixture ->

            val cache = fixture.createDistributedCache()

            cache.use {
                it.put(CacheKey("user:1"), "John")
                it.put(CacheKey("user:2"), "Alice")
                it.put(CacheKey("user:3"), "Bob")

                assertEquals(
                    "John",
                    it.get(CacheKey("user:1"))
                )

                assertEquals(
                    "Alice",
                    it.get(CacheKey("user:2"))
                )

                assertEquals(
                    "Bob",
                    it.get(CacheKey("user:3"))
                )
            }
        }
    }

    @Test
    fun `should DELETE values remotely`() {
        DistributedCacheTestFixture().use { fixture ->

            fixture.createDistributedCache().use { cache ->

                val key = CacheKey("user:1")

                cache.put(key, "John")

                assertTrue(cache.delete(key))

                assertFalse(cache.delete(key))

                assertNull(cache.get(key))
            }
        }
    }

    @Test
    fun `should check whether keys exist`() {
        DistributedCacheTestFixture().use { fixture ->

            fixture.createDistributedCache().use { cache ->

                val key = CacheKey("user:1")

                assertFalse(cache.exists(key))

                cache.put(key, "John")

                assertTrue(cache.exists(key))
            }
        }
    }

    @Test
    fun `should aggregate statistics across all nodes`() {
        DistributedCacheTestFixture().use { fixture ->

            fixture.createDistributedCache().use { cache ->

                repeat(100) { index ->
                    cache.put(
                        CacheKey("user:$index"),
                        "User $index"
                    )
                }

                val stats = cache.stats()

                assertEquals(100, stats.size)
            }
        }
    }

    @Test
    fun `should reject operations after close`() {
        DistributedCacheTestFixture().use { fixture ->

            val cache = fixture.createDistributedCache()

            cache.close()

            assertThrows(IllegalStateException::class.java) {
                cache.get(CacheKey("user:1"))
            }
        }
    }

    @Test
    fun `should distribute keys across independent nodes`() {
        DistributedCacheTestFixture().use { fixture ->

            fixture.createDistributedCache().use { cache ->

                repeat(1000) { index ->
                    cache.put(
                        CacheKey("key:$index"),
                        "value:$index"
                    )
                }

                val nodeSizes = fixture.nodes.map { node ->
                    CacheClient(
                        node.host,
                        node.port
                    ).use { client ->
                        client.stats().size
                    }
                }

                assertEquals(1000, nodeSizes.sum())

                assertTrue(
                    nodeSizes.all { it > 0 },
                    "Every node should receive some keys"
                )
            }
        }
    }

    @Test
    fun `should handle concurrent operations across distributed nodes`() {
        DistributedCacheTestFixture(
            nodeCount = 3,
            maxSize = 1_000
        ).use { fixture ->

            fixture.createDistributedCache(
                connectionsPerNode = 4
            ).use { cache ->

                val executor = Executors.newFixedThreadPool(10)

                try {
                    val futures = (1..300).map { index ->
                        executor.submit<String?> {
                            val key = CacheKey("user:$index")

                            cache.put(key, "value:$index")

                            cache.get(key)
                        }
                    }

                    futures.forEachIndexed { index, future ->
                        assertEquals(
                            "value:${index + 1}",
                            future.get()
                        )
                    }

                    assertEquals(300, cache.stats().size)

                } finally {
                    executor.shutdownNow()
                }
            }
        }
    }
}