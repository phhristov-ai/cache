package com.example.cache.replication

import com.example.cache.client.DistributedCacheTestFixture
import com.example.cache.core.CacheKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ReplicationIntegrationTest {

    @Test
    fun `should replicate entries to all configured nodes`() {
        DistributedCacheTestFixture(
            nodeCount = 3
        ).use { fixture ->

            fixture.createDistributedCache(
                replicationFactor = 3
            ).use { cache ->

                cache.put(
                    CacheKey("user:123"),
                    "John"
                )

                // Every node should have a copy.
                fixture.nodes.forEach { node ->

                    fixture.createClient(node.id).use { client ->

                        assertEquals(
                            "John",
                            client.get(CacheKey("user:123"))
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `should replicate entries with TTL`() {
        DistributedCacheTestFixture(
            nodeCount = 3
        ).use { fixture ->

            fixture.createDistributedCache(
                replicationFactor = 3
            ).use { cache ->

                cache.put(
                    key = CacheKey("temporary"),
                    value = "value",
                    ttlMillis = 60_000
                )

                fixture.nodes.forEach { node ->

                    fixture.createClient(node.id).use { client ->

                        assertEquals(
                            "value",
                            client.get(CacheKey("temporary"))
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `should delete entries from all replicas`() {
        DistributedCacheTestFixture(
            nodeCount = 3
        ).use { fixture ->

            fixture.createDistributedCache(
                replicationFactor = 3
            ).use { cache ->

                val key = CacheKey("user:123")

                cache.put(key, "John")

                assertEquals(true, cache.delete(key))

                fixture.nodes.forEach { node ->

                    fixture.createClient(node.id).use { client ->

                        assertFalse(client.exists(key))
                    }
                }
            }
        }
    }

    @Test
    fun `should work with replication factor one`() {
        DistributedCacheTestFixture(
            nodeCount = 3
        ).use { fixture ->

            fixture.createDistributedCache(
                replicationFactor = 1
            ).use { cache ->

                cache.put(
                    CacheKey("key"),
                    "value"
                )

                assertEquals(
                    "value",
                    cache.get(CacheKey("key"))
                )
            }
        }
    }

    @Test
    fun `should reject zero replication factor`() {
        DistributedCacheTestFixture(
            nodeCount = 2
        ).use { fixture ->

            assertThrows<IllegalArgumentException> {
                fixture.createDistributedCache(
                    replicationFactor = 0
                )
            }
        }
    }
}