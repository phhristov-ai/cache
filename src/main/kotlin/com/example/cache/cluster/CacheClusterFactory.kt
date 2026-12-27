package com.example.cache.cluster

import com.example.cache.client.DistributedCache
import com.example.cache.partitioning.ConsistentHashRing
import com.example.cache.partitioning.NodeRouter

object CacheClusterFactory {

    fun create(
        nodes: Collection<CacheNode>,
        connectionsPerNode: Int = 4,
        replicationFactor: Int = 1
    ): DistributedCache {

        require(replicationFactor > 0) {
            "Replication factor must be positive"
        }

        val ring = ConsistentHashRing(
            virtualNodesPerNode = 100
        )

        nodes.forEach(ring::addNode)

        return DistributedCache(
            router = NodeRouter(ring),
            nodes = nodes,
            connectionsPerNode = connectionsPerNode,
            replicationFactor = replicationFactor
        )
    }
}