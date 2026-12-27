package com.example.cache.replication

class ReplicationException(
    message: String,
    val failedNodeIds: List<String>,
    cause: Throwable? = null
) : RuntimeException(message, cause)