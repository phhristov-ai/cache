package com.example.cache.partitioning

import com.example.cache.cluster.CacheNode
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ConsistentHashRingTest {

    private lateinit var ring: ConsistentHashRing

    private val nodeA = CacheNode(
        id = "node-A",
        host = "127.0.0.1",
        port = 9000,
        migrationPort = 10000
    )

    private val nodeB = CacheNode(
        id = "node-B",
        host = "127.0.0.1",
        port = 9001,
        migrationPort = 10001
    )

    private val nodeC = CacheNode(
        id = "node-C",
        host = "127.0.0.1",
        port = 9002,
        migrationPort = 10002
    )

    @BeforeEach
    fun setUp() {
        ring = ConsistentHashRing(
            virtualNodesPerNode = 100
        )
    }

    @Test
    fun `should return null when ring is empty`() {
        assertNull(ring.getNode("username"))
    }

    @Test
    fun `should return only available node`() {
        ring.addNode(nodeA)

        assertEquals(
            nodeA,
            ring.getNode("username")
        )
    }

    @Test
    fun `should distribute keys across multiple nodes`() {
        ring.addNode(nodeA)
        ring.addNode(nodeB)
        ring.addNode(nodeC)

        val assignedNodes = (1..1000)
            .map { ring.getNode("key-$it")!! }
            .toSet()

        assertEquals(
            3,
            assignedNodes.size
        )
    }

    @Test
    fun `same key should always map to same node`() {
        ring.addNode(nodeA)
        ring.addNode(nodeB)
        ring.addNode(nodeC)

        val firstResult = ring.getNode("username")

        repeat(100) {
            assertEquals(
                firstResult,
                ring.getNode("username")
            )
        }
    }

    @Test
    fun `should increase virtual node count when adding nodes`() {
        ring.addNode(nodeA)
        ring.addNode(nodeB)

        assertEquals(
            200,
            ring.virtualNodeCount()
        )
    }

    @Test
    fun `should remove all virtual nodes of removed physical node`() {
        ring.addNode(nodeA)
        ring.addNode(nodeB)
        ring.addNode(nodeC)

        assertTrue(ring.removeNode("node-B"))

        assertEquals(2, ring.size())
        assertEquals(200, ring.virtualNodeCount())

        assertFalse(
            ring.getNodes().any { it.id == "node-B" }
        )
    }

    @Test
    fun `removing unknown node should return false`() {
        ring.addNode(nodeA)

        assertFalse(
            ring.removeNode("unknown")
        )
    }

    @Test
    fun `adding duplicate node should fail`() {
        ring.addNode(nodeA)

        assertThrows(IllegalArgumentException::class.java) {
            ring.addNode(nodeA)
        }
    }

    @Test
    fun `adding node should only remap a portion of keys`() {
        ring.addNode(nodeA)
        ring.addNode(nodeB)
        ring.addNode(nodeC)

        val keys = (1..10_000).map { "key-$it" }

        val originalAssignments = keys.associateWith {
            ring.getNode(it)!!.id
        }

        val nodeD = CacheNode(
            id = "node-D",
            host = "127.0.0.1",
            port = 9003,
            migrationPort = 10003
        )

        ring.addNode(nodeD)

        val changedAssignments = keys.count { key ->
            originalAssignments[key] != ring.getNode(key)!!.id
        }

        assertTrue(changedAssignments > 0)
        assertTrue(changedAssignments < keys.size / 2)
    }
}