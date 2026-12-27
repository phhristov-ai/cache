
package com.example.cache.client

import com.example.cache.core.CacheKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.Executors

class CacheClientTest {

    @Test
    fun `should PUT and GET values remotely`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->
            fixture.createClient("node-1").use { client ->

                client.put(CacheKey("user:1"), "John")

                assertEquals(
                    "John",
                    client.get(CacheKey("user:1"))
                )
            }
        }
    }

    @Test
    fun `should DELETE values remotely`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->
            fixture.createClient("node-1").use { client ->

                client.put(CacheKey("user:1"), "John")

                assertTrue(client.delete(CacheKey("user:1")))
                assertFalse(client.delete(CacheKey("user:1")))
            }
        }
    }

    @Test
    fun `should check existence remotely`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->
            fixture.createClient("node-1").use { client ->

                client.put(CacheKey("user:1"), "John")

                assertTrue(client.exists(CacheKey("user:1")))
                assertFalse(client.exists(CacheKey("missing")))
            }
        }
    }

    @Test
    fun `should return null for missing keys`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->
            fixture.createClient("node-1").use { client ->

                assertEquals(
                    null,
                    client.get(CacheKey("missing"))
                )
            }
        }
    }

    @Test
    fun `should forward TTL to remote cache`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->
            fixture.createClient("node-1").use { client ->

                client.put(
                    CacheKey("temporary"),
                    "value",
                    ttlMillis = 60_000
                )

                assertEquals(
                    "value",
                    client.get(CacheKey("temporary"))
                )
            }
        }
    }

    @Test
    fun `should expose remote cache statistics`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->
            fixture.createClient("node-1").use { client ->

                client.put(CacheKey("user:1"), "John")
                client.get(CacheKey("user:1"))
                client.get(CacheKey("missing"))

                val stats = client.stats()

                assertEquals(1, stats.hits)
                assertEquals(1, stats.misses)
                assertEquals(1, stats.size)
            }
        }
    }

    @Test
    fun `should reject operations after close`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->
            val client = fixture.createClient("node-1")

            client.close()

            assertThrows(IllegalStateException::class.java) {
                client.get(CacheKey("user:1"))
            }
        }
    }

    @Test
    fun `should return server error for invalid TTL`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->
            fixture.createClient("node-1").use { client ->

                assertThrows(CacheServerException::class.java) {
                    client.put(
                        CacheKey("invalid"),
                        "value",
                        ttlMillis = -1
                    )
                }
            }
        }
    }

    @Test
    fun `should handle concurrent client requests`() {
        DistributedCacheTestFixture(
            nodeCount = 1,
            maxSize = 1_000
        ).use { fixture ->

            fixture.createClient("node-1").use { client ->

                val executor = Executors.newFixedThreadPool(10)

                try {
                    val futures = (1..100).map { index ->
                        executor.submit<String?> {
                            client.put(
                                CacheKey("key:$index"),
                                "value:$index"
                            )

                            client.get(CacheKey("key:$index"))
                        }
                    }

                    futures.forEachIndexed { index, future ->
                        assertEquals(
                            "value:${index + 1}",
                            future.get()
                        )
                    }

                } finally {
                    executor.shutdownNow()
                }

                assertEquals(100, client.stats().size)
            }
        }
    }
}
