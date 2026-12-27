package com.example.cache.cluster

enum class NodeHealth {
    HEALTHY,
    SUSPECT,
    UNAVAILABLE
}

data class NodeHealthStatus(
    val nodeId: String,
    val health: NodeHealth,
    val consecutiveFailures: Int,
    val lastSuccessfulAtMillis: Long?,
    val lastFailureAtMillis: Long?
)