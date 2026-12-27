package com.example.cache.partitioning

import com.example.cache.cluster.CacheNode
import com.example.cache.core.CacheKey

class NodeRouter(
    private val ring: ConsistentHashRing
) {

    fun route(key: CacheKey): CacheNode {
        return ring.getNode(key.value)
            ?: throw IllegalStateException(
                "No available cache nodes"
            )
    }

    fun routeAll(
        key: CacheKey,
        replicaCount: Int
    ): List<CacheNode> {
        return ring.getNodesForKey(
            key = key.value,
            replicaCount = replicaCount
        )
    }
}