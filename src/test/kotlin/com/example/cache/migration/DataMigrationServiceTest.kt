package com.example.cache.migration

import com.example.cache.core.CacheKey
import com.example.cache.client.DistributedCacheTestFixture
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertNotNull
import org.junit.jupiter.api.assertThrows

class DataMigrationServiceTest {

    @Test
    fun `should migrate all entries between nodes`() {
        DistributedCacheTestFixture(
            nodeCount = 2
        ).use { fixture ->

            val source = fixture.getNode("node-1")
            val destination = fixture.getNode("node-2")

            fixture.createClient(source.id).use { client ->

                repeat(250) { index ->
                    client.put(
                        CacheKey("key:$index"),
                        "value:$index"
                    )
                }
            }

            val migrationService = DataMigrationService(
                batchSize = 50
            )

            val result = migrationService.migrate(
                source = source,
                destination = destination
            )

            assertEquals(
                MigrationStatus.COMPLETED,
                result.status
            )

            assertEquals(
                250,
                result.migratedEntries
            )

            assertEquals(
                5,
                result.batchesTransferred
            )

            fixture.createClient(destination.id).use { client ->

                repeat(250) { index ->
                    assertEquals(
                        "value:$index",
                        client.get(CacheKey("key:$index"))
                    )
                }
            }
        }
    }

    @Test
    fun `should complete migration when source cache is empty`() {
        DistributedCacheTestFixture(
            nodeCount = 2
        ).use { fixture ->

            val source = fixture.getNode("node-1")
            val destination = fixture.getNode("node-2")

            val service = DataMigrationService(
                batchSize = 50
            )

            val result = service.migrate(
                source,
                destination
            )

            assertEquals(MigrationStatus.COMPLETED, result.status)
            assertEquals(0, result.migratedEntries)
            assertEquals(0, result.batchesTransferred)
        }
    }

    @Test
    fun `should migrate entries when final batch is smaller than batch size`() {
        DistributedCacheTestFixture(
            nodeCount = 2
        ).use { fixture ->

            val source = fixture.getNode("node-1")
            val destination = fixture.getNode("node-2")

            fixture.createClient(source.id).use { client ->
                repeat(23) { index ->
                    client.put(
                        CacheKey("key:$index"),
                        "value:$index"
                    )
                }
            }

            val service = DataMigrationService(
                batchSize = 10
            )

            val result = service.migrate(
                source,
                destination
            )

            assertEquals(MigrationStatus.COMPLETED, result.status)
            assertEquals(23, result.migratedEntries)
            assertEquals(3, result.batchesTransferred)

            fixture.createClient(destination.id).use { client ->
                repeat(23) { index ->
                    assertEquals(
                        "value:$index",
                        client.get(CacheKey("key:$index"))
                    )
                }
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

            val service = DataMigrationService(
                batchSize = 20
            )

            val result = service.migrate(
                source = source,
                destination = destination
            ) { key ->
                key.substringAfter(":").toInt() % 2 == 0
            }

            assertEquals(MigrationStatus.COMPLETED, result.status)
            assertEquals(50, result.migratedEntries)
            assertEquals(5, result.batchesTransferred)

            fixture.createClient(destination.id).use { client ->

                repeat(100) { index ->
                    val value = client.get(CacheKey("key:$index"))

                    if (index % 2 == 0) {
                        assertEquals("value:$index", value)
                    } else {
                        assertEquals(null, value)
                    }
                }
            }
        }
    }

    @Test
    fun `should complete without transferring batches when predicate rejects all entries`() {
        DistributedCacheTestFixture(
            nodeCount = 2
        ).use { fixture ->

            val source = fixture.getNode("node-1")
            val destination = fixture.getNode("node-2")

            fixture.createClient(source.id).use { client ->
                repeat(50) { index ->
                    client.put(
                        CacheKey("key:$index"),
                        "value:$index"
                    )
                }
            }

            val service = DataMigrationService(
                batchSize = 10
            )

            val result = service.migrate(
                source,
                destination
            ) { false }

            assertEquals(MigrationStatus.COMPLETED, result.status)
            assertEquals(0, result.migratedEntries)
            assertEquals(0, result.batchesTransferred)
        }
    }

    @Test
    fun `should reject zero batch size`() {
        assertThrows<IllegalArgumentException> {
            DataMigrationService(batchSize = 0)
        }
    }

    @Test
    fun `should reject negative batch size`() {
        assertThrows<IllegalArgumentException> {
            DataMigrationService(batchSize = -1)
        }
    }

    @Test
    fun `should fail when destination migration server is unavailable`() {
        DistributedCacheTestFixture(
            nodeCount = 2
        ).use { fixture ->

            val source = fixture.getNode("node-1")
            val destination = fixture.getNode("node-2")

            fixture.stopNode(destination.id)

            val result = DataMigrationService().migrate(
                source = source,
                destination = destination
            )

            assertEquals(MigrationStatus.FAILED, result.status)
            assertNotNull(result.errorMessage)
        }
    }

    @Test
    fun `should preserve source entries after migration`() {
        DistributedCacheTestFixture(
            nodeCount = 2
        ).use { fixture ->

            val source = fixture.getNode("node-1")
            val destination = fixture.getNode("node-2")

            fixture.createClient(source.id).use { client ->
                repeat(30) { index ->
                    client.put(
                        CacheKey("key:$index"),
                        "value:$index"
                    )
                }
            }

            val result = DataMigrationService(
                batchSize = 10
            ).migrate(
                source,
                destination
            )

            assertEquals(MigrationStatus.COMPLETED, result.status)

            fixture.createClient(source.id).use { client ->
                repeat(30) { index ->
                    assertEquals(
                        "value:$index",
                        client.get(CacheKey("key:$index"))
                    )
                }
            }
        }
    }

    @Test
    fun `should migrate entries without removing unrelated destination entries`() {
        DistributedCacheTestFixture(
            nodeCount = 2
        ).use { fixture ->

            val source = fixture.getNode("node-1")
            val destination = fixture.getNode("node-2")

            fixture.createClient(source.id).use { client ->
                repeat(20) { index ->
                    client.put(
                        CacheKey("source:$index"),
                        "source-value:$index"
                    )
                }
            }

            fixture.createClient(destination.id).use { client ->
                client.put(
                    CacheKey("existing-key"),
                    "existing-value"
                )
            }

            val result = DataMigrationService(
                batchSize = 5
            ).migrate(
                source,
                destination
            )

            assertEquals(MigrationStatus.COMPLETED, result.status)
            assertEquals(20, result.migratedEntries)

            fixture.createClient(destination.id).use { client ->

                assertEquals(
                    "existing-value",
                    client.get(CacheKey("existing-key"))
                )

                repeat(20) { index ->
                    assertEquals(
                        "source-value:$index",
                        client.get(CacheKey("source:$index"))
                    )
                }
            }
        }
    }

}