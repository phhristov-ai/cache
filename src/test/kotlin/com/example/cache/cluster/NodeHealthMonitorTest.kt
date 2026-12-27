package com.example.cache.cluster

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class NodeHealthMonitorTest {

    @Test
    fun `new node should be healthy`() {
        val monitor = NodeHealthMonitor()

        monitor.registerNode("node-A")

        assertEquals(
            NodeHealth.HEALTHY,
            monitor.getStatus("node-A").health
        )
    }

    @Test
    fun `first failure should mark node as suspect`() {
        val monitor = NodeHealthMonitor()

        monitor.registerNode("node-A")
        monitor.recordFailure("node-A")

        assertEquals(
            NodeHealth.SUSPECT,
            monitor.getStatus("node-A").health
        )
    }

    @Test
    fun `three failures should mark node unavailable`() {
        val monitor = NodeHealthMonitor()

        monitor.registerNode("node-A")

        repeat(3) {
            monitor.recordFailure("node-A")
        }

        assertEquals(
            NodeHealth.UNAVAILABLE,
            monitor.getStatus("node-A").health
        )
    }

    @Test
    fun `successful request should restore healthy status`() {
        val monitor = NodeHealthMonitor()

        monitor.registerNode("node-A")

        repeat(3) {
            monitor.recordFailure("node-A")
        }

        monitor.recordSuccess("node-A")

        val status = monitor.getStatus("node-A")

        assertEquals(NodeHealth.HEALTHY, status.health)
        assertEquals(0, status.consecutiveFailures)
        assertNotNull(status.lastSuccessfulAtMillis)
    }

    @Test
    fun `should support multiple nodes`() {
        val monitor = NodeHealthMonitor()

        monitor.registerNode("node-A")
        monitor.registerNode("node-B")

        repeat(3) {
            monitor.recordFailure("node-A")
        }

        assertEquals(
            NodeHealth.UNAVAILABLE,
            monitor.getStatus("node-A").health
        )

        assertEquals(
            NodeHealth.HEALTHY,
            monitor.getStatus("node-B").health
        )
    }

    @Test
    fun `should remove node health information`() {
        val monitor = NodeHealthMonitor()

        monitor.registerNode("node-A")

        assertTrue(monitor.removeNode("node-A"))

        assertFalse(monitor.removeNode("node-A"))
    }
}