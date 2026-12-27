package com.example.cache.cluster

interface ClusterMembership {

    fun addNode(node: CacheNode)

    fun removeNode(nodeId: String): CacheNode?

    fun getNode(nodeId: String): CacheNode?

    fun getNodes(): List<CacheNode>
}