package com.example.cache.cluster

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class DefaultClusterMembershipTest {

    private fun node(
        id: String,
        port: Int
    ) = CacheNode(
        id = id,
        host = "127.0.0.1",
        port = port,
        migrationPort = port + 1000
    )

    @Test
    fun `should register node`() {
        val membership = DefaultClusterMembership()

        membership.addNode(node("node-A", 9000))

        assertEquals(1, membership.getNodes().size)
        assertNotNull(membership.getNode("node-A"))
    }

    @Test
    fun `should remove node`() {
        val membership = DefaultClusterMembership(
            listOf(node("node-A", 9000))
        )

        val removed = membership.removeNode("node-A")

        assertNotNull(removed)
        assertNull(membership.getNode("node-A"))
    }

    @Test
    fun `should reject duplicate node IDs`() {
        val membership = DefaultClusterMembership(
            listOf(node("node-A", 9000))
        )

        assertThrows(IllegalArgumentException::class.java) {
            membership.addNode(node("node-A", 9001))
        }
    }

    @Test
    fun `should reject duplicate endpoints`() {
        val membership = DefaultClusterMembership(
            listOf(node("node-A", 9000))
        )

        assertThrows(IllegalArgumentException::class.java) {
            membership.addNode(node("node-B", 9000))
        }
    }

    @Test
    fun `should return immutable snapshot of nodes`() {
        val membership = DefaultClusterMembership(
            listOf(node("node-A", 9000))
        )

        val snapshot = membership.getNodes()

        membership.addNode(node("node-B", 9001))

        assertEquals(1, snapshot.size)
        assertEquals(2, membership.getNodes().size)
    }
}