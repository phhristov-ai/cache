package com.example.cache.migration

import com.example.cache.cluster.CacheNode
import com.example.cache.partitioning.ConsistentHashRing

class MigrationPlanner {

    fun planNodeAddition(
        currentRing: ConsistentHashRing,
        newNode: CacheNode
    ): List<MigrationPlan> {

        val updatedRing = currentRing.copy()
        updatedRing.addNode(newNode)

        return currentRing.getNodes().mapNotNull { source ->

            // The new node only receives keys previously owned
            // by existing nodes.
            if (source.id == newNode.id) {
                return@mapNotNull null
            }

            MigrationPlan(
                source = source,
                destination = newNode
            )
        }
    }

    fun shouldMigrate(
        key: String,
        currentRing: ConsistentHashRing,
        updatedRing: ConsistentHashRing,
        source: CacheNode,
        destination: CacheNode
    ): Boolean {

        val oldOwner = currentRing.getNode(key)
        val newOwner = updatedRing.getNode(key)

        return oldOwner?.id == source.id &&
                newOwner?.id == destination.id
    }

    fun planNodeRemoval(
        currentRing: ConsistentHashRing,
        nodeId: String
    ): List<MigrationPlan> {

        val source = currentRing.getNodes()
            .firstOrNull { it.id == nodeId }
            ?: throw IllegalArgumentException(
                "Node does not exist: $nodeId"
            )

        val updatedRing = currentRing.copy()

        check(updatedRing.removeNode(nodeId)) {
            "Failed to remove node: $nodeId"
        }

        return updatedRing.getNodes().map { destination ->
            MigrationPlan(
                source = source,
                destination = destination
            )
        }
    }
}