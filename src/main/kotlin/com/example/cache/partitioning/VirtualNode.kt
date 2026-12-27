package com.example.cache.partitioning

import com.example.cache.cluster.CacheNode

data class VirtualNode(
    val node: CacheNode,
    val replicaIndex: Int,
    val hash: Long
)