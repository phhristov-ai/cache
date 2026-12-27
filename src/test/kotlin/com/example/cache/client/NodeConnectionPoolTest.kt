
package com.example.cache.client

import com.example.cache.core.CacheKey
import com.example.cache.migration.DataMigrationService
import com.example.cache.migration.MigrationStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.util.concurrent.Executors

class NodeConnectionPoolTest {

    @Test
    fun `should execute operations using pooled connections`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->

            val node = fixture.getNode("node-1")

            NodeConnectionPool(
                host = node.host,
                port = node.port,
                poolSize = 4
            ).use { pool ->

                pool.withClient { client ->
                    client.put(
                        CacheKey("user:1"),
                        "John"
                    )
                }

                val result = pool.withClient { client ->
                    client.get(CacheKey("user:1"))
                }

                assertEquals("John", result)
            }
        }
    }

    @Test
    fun `should handle concurrent requests using multiple connections`() {
        DistributedCacheTestFixture(
            nodeCount = 1,
            maxSize = 1_000
        ).use { fixture ->

            val node = fixture.getNode("node-1")

            NodeConnectionPool(
                host = node.host,
                port = node.port,
                poolSize = 4
            ).use { pool ->

                val executor = Executors.newFixedThreadPool(10)

                try {
                    val futures = (1..100).map { index ->
                        executor.submit<String?> {
                            pool.withClient { client ->
                                client.put(
                                    CacheKey("key:$index"),
                                    "value:$index"
                                )

                                client.get(CacheKey("key:$index"))
                            }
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

                val stats = pool.withClient { client ->
                    client.stats()
                }

                assertEquals(100, stats.size)
            }
        }
    }

    @Test
    fun `should return connection to pool after operation failure`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->

            val node = fixture.getNode("node-1")

            NodeConnectionPool(
                host = node.host,
                port = node.port,
                poolSize = 1
            ).use { pool ->

                assertThrows(IllegalStateException::class.java) {
                    pool.withClient {
                        throw IllegalStateException("Test failure")
                    }
                }

                val result = pool.withClient { client ->
                    client.get(CacheKey("missing"))
                }

                assertEquals(null, result)
            }
        }
    }

    @Test
    fun `should reject operations after close`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->

            val node = fixture.getNode("node-1")

            val pool = NodeConnectionPool(
                host = node.host,
                port = node.port,
                poolSize = 2
            )

            pool.close()

            assertThrows(IllegalStateException::class.java) {
                pool.withClient {
                    it.get(CacheKey("missing"))
                }
            }
        }
    }

    @Test
    fun `should replace broken connection after server restart`() {
        DistributedCacheTestFixture(nodeCount = 1).use { fixture ->

            val node = fixture.getNode("node-1")

            NodeConnectionPool(
                host = node.host,
                port = node.port,
                poolSize = 1
            ).use { pool ->

                pool.withClient { client ->
                    client.put(
                        CacheKey("user:1"),
                        "John"
                    )
                }

                // Simulate server failure.
                fixture.stopNode("node-1")

                assertThrows(CacheClientException::class.java) {
                    pool.withClient { client ->
                        client.get(CacheKey("user:1"))
                    }
                }

                // Bring the same node back.
                fixture.restartNode("node-1")

                // A new connection should be created automatically.
                val result = pool.withClient { client ->
                    client.get(CacheKey("user:1"))
                }

                assertEquals("John", result)
            }
        }
    }

    @Test
    fun `should migrate only entries matching predicate`() {
        DistributedCacheTestFixture(
            nodeCount = 2
        ).use { fixture ->

            val source = fixture.getNode("node-1")
            val destination = fixture.getNode("node-2")

            fixture.createClient(source.id).use { client ->

                repeat(100) { index ->
                    client.put(
                        CacheKey("key:$index"),
                        "value:$index"
                    )
                }
            }

            val migrationService = DataMigrationService(
                batchSize = 20
            )

            val result = migrationService.migrate(
                source = source,
                destination = destination
            ) { key ->
                key.substringAfter(":").toInt() % 2 == 0
            }

            assertEquals(
                MigrationStatus.COMPLETED,
                result.status
            )

            assertEquals(50, result.migratedEntries)

            fixture.createClient(destination.id).use { client ->

                repeat(100) { index ->

                    val value = client.get(
                        CacheKey("key:$index")
                    )

                    if (index % 2 == 0) {
                        assertEquals("value:$index", value)
                    } else {
                        assertEquals(null, value)
                    }
                }
            }
        }
    }
}
