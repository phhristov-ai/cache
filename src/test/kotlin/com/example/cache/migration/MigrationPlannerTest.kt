package com.example.cache.migration

import com.example.cache.client.DistributedCacheTestFixture
import com.example.cache.cluster.CacheNode
import com.example.cache.core.CacheKey
import com.example.cache.partitioning.ConsistentHashRing
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MigrationPlannerTest {

    private fun createNode(id: String, port: Int) =
        CacheNode(
            id = id,
            host = "127.0.0.1",
            port = port,
            migrationPort = port + 1000
        )

    @Test
    fun `should create migration plans when adding node`() {

        val node1 = createNode("node-1", 9000)
        val node2 = createNode("node-2", 9001)
        val node3 = createNode("node-3", 9002)

        val ring = ConsistentHashRing()

        ring.addNode(node1)
        ring.addNode(node2)

        val planner = MigrationPlanner()

        val plans = planner.planNodeAddition(
            currentRing = ring,
            newNode = node3
        )

        assertEquals(2, plans.size)

        assertTrue(
            plans.all { it.destination.id == node3.id }
        )

        assertEquals(
            setOf(node1.id, node2.id),
            plans.map { it.source.id }.toSet()
        )

        // Planning must not modify the original ring.
        assertEquals(2, ring.size())
    }

    @Test
    fun `should create migration plans when removing node`() {

        val node1 = createNode("node-1", 9000)
        val node2 = createNode("node-2", 9001)
        val node3 = createNode("node-3", 9002)

        val ring = ConsistentHashRing()

        ring.addNode(node1)
        ring.addNode(node2)
        ring.addNode(node3)

        val planner = MigrationPlanner()

        val plans = planner.planNodeRemoval(
            currentRing = ring,
            nodeId = node2.id
        )

        assertEquals(2, plans.size)

        assertTrue(
            plans.all { it.source.id == node2.id }
        )

        assertEquals(
            setOf(node1.id, node3.id),
            plans.map { it.destination.id }.toSet()
        )

        // Planning must not modify the original ring.
        assertEquals(3, ring.size())
    }

    @Test
    fun `should migrate only keys reassigned after node addition`() {

        DistributedCacheTestFixture(
            nodeCount = 3
        ).use { fixture ->

            val node1 = fixture.getNode("node-1")
            val node2 = fixture.getNode("node-2")
            val node3 = fixture.getNode("node-3")

            val currentRing = ConsistentHashRing()

            currentRing.addNode(node1)
            currentRing.addNode(node2)

            val updatedRing = currentRing.copy()
            updatedRing.addNode(node3)

            // Populate both existing nodes with test data.
            repeat(200) { index ->

                val key = "key:$index"
                val owner = currentRing.getNode(key)!!

                fixture.createClient(owner.id).use { client ->
                    client.put(
                        CacheKey(key),
                        "value:$index"
                    )
                }
            }

            val planner = MigrationPlanner()
            val migrationService = DataMigrationService(
                batchSize = 25
            )

            val plans = planner.planNodeAddition(
                currentRing,
                node3
            )

            var expectedMigrations = 0

            plans.forEach { plan ->

                val result = migrationService.migrate(
                    source = plan.source,
                    destination = plan.destination
                ) { key ->

                    planner.shouldMigrate(
                        key = key,
                        currentRing = currentRing,
                        updatedRing = updatedRing,
                        source = plan.source,
                        destination = plan.destination
                    )
                }

                assertEquals(
                    MigrationStatus.COMPLETED,
                    result.status
                )

                expectedMigrations += result.migratedEntries
            }

            val expectedCount = (0 until 200).count { index ->
                val key = "key:$index"

                currentRing.getNode(key)?.id !=
                        updatedRing.getNode(key)?.id
            }

            assertEquals(expectedCount, expectedMigrations)

            // Verify the destination actually contains its reassigned keys.
            fixture.createClient(node3.id).use { client ->

                repeat(200) { index ->

                    val key = "key:$index"

                    if (updatedRing.getNode(key)?.id == node3.id) {
                        assertEquals(
                            "value:$index",
                            client.get(CacheKey(key))
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `should return no migration plans when adding first node`() {
        val ring = ConsistentHashRing()
        val newNode = createNode("node-1", 9000)

        val planner = MigrationPlanner()

        val plans = planner.planNodeAddition(
            currentRing = ring,
            newNode = newNode
        )

        assertTrue(plans.isEmpty())
        assertEquals(0, ring.size())
    }

    @Test
    fun `should throw when removing unknown node`() {
        val ring = ConsistentHashRing()

        ring.addNode(createNode("node-1", 9000))
        ring.addNode(createNode("node-2", 9001))

        val planner = MigrationPlanner()

        val exception = org.junit.jupiter.api.assertThrows<
                IllegalArgumentException
                > {
            planner.planNodeRemoval(
                currentRing = ring,
                nodeId = "unknown-node"
            )
        }

        assertTrue(exception.message!!.contains("Node does not exist"))
        assertEquals(2, ring.size())
    }

    @Test
    fun `should return no migration plans when removing last node`() {
        val ring = ConsistentHashRing()
        val node = createNode("node-1", 9000)

        ring.addNode(node)

        val planner = MigrationPlanner()

        val plans = planner.planNodeRemoval(
            currentRing = ring,
            nodeId = node.id
        )

        assertTrue(plans.isEmpty())

        // Original ring must remain unchanged.
        assertEquals(1, ring.size())
    }

    @Test
    fun `should identify keys reassigned to new node`() {
        val node1 = createNode("node-1", 9000)
        val node2 = createNode("node-2", 9001)
        val node3 = createNode("node-3", 9002)

        val currentRing = ConsistentHashRing()
        currentRing.addNode(node1)
        currentRing.addNode(node2)

        val updatedRing = currentRing.copy()
        updatedRing.addNode(node3)

        val planner = MigrationPlanner()

        val plans = planner.planNodeAddition(
            currentRing,
            node3
        )

        var checkedKeys = 0

        repeat(1000) { index ->
            val key = "key:$index"

            val oldOwner = currentRing.getNode(key)!!
            val newOwner = updatedRing.getNode(key)!!

            val shouldMove = oldOwner.id != newOwner.id

            val matchingPlan = plans.any { plan ->
                planner.shouldMigrate(
                    key = key,
                    currentRing = currentRing,
                    updatedRing = updatedRing,
                    source = plan.source,
                    destination = plan.destination
                )
            }

            assertEquals(shouldMove, matchingPlan)
            checkedKeys++
        }

        assertEquals(1000, checkedKeys)
    }

    @Test
    fun `should not migrate keys owned by another source`() {
        val node1 = createNode("node-1", 9000)
        val node2 = createNode("node-2", 9001)
        val node3 = createNode("node-3", 9002)

        val currentRing = ConsistentHashRing()
        currentRing.addNode(node1)
        currentRing.addNode(node2)

        val updatedRing = currentRing.copy()
        updatedRing.addNode(node3)

        val planner = MigrationPlanner()

        val key = (0 until 1000)
            .map { "key:$it" }
            .firstOrNull {
                currentRing.getNode(it)?.id == node1.id
            }!!

        assertEquals(
            false,
            planner.shouldMigrate(
                key = key,
                currentRing = currentRing,
                updatedRing = updatedRing,
                source = node2,
                destination = node3
            )
        )
    }

    @Test
    fun `should create migration plans for every remaining node when removing node`() {
        val nodes = (1..5).map {
            createNode("node-$it", 9000 + it)
        }

        val ring = ConsistentHashRing()
        nodes.forEach(ring::addNode)

        val planner = MigrationPlanner()

        val plans = planner.planNodeRemoval(
            currentRing = ring,
            nodeId = "node-3"
        )

        assertEquals(4, plans.size)

        assertTrue(
            plans.all {
                it.source.id == "node-3"
            }
        )

        assertEquals(
            setOf("node-1", "node-2", "node-4", "node-5"),
            plans.map { it.destination.id }.toSet()
        )

        assertEquals(5, ring.size())
    }


}