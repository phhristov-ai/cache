package com.example.cache.migration

import com.example.cache.cluster.CacheNode

data class MigrationPlan(
    val source: CacheNode,
    val destination: CacheNode
)