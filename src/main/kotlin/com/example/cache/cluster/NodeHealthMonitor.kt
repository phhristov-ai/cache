package com.example.cache.cluster

class NodeHealthMonitor(
    private val failureThreshold: Int = 3
) {

    private val statuses =
        mutableMapOf<String, NodeHealthStatus>()

    init {
        require(failureThreshold > 0) {
            "Failure threshold must be positive"
        }
    }

    @Synchronized
    fun registerNode(nodeId: String) {
        statuses.putIfAbsent(
            nodeId,
            NodeHealthStatus(
                nodeId = nodeId,
                health = NodeHealth.HEALTHY,
                consecutiveFailures = 0,
                lastSuccessfulAtMillis = null,
                lastFailureAtMillis = null
            )
        )
    }

    @Synchronized
    fun recordSuccess(nodeId: String) {
        val current = getStatus(nodeId)

        statuses[nodeId] = current.copy(
            health = NodeHealth.HEALTHY,
            consecutiveFailures = 0,
            lastSuccessfulAtMillis = System.currentTimeMillis()
        )
    }

    @Synchronized
    fun recordFailure(nodeId: String) {
        val current = getStatus(nodeId)

        val failures = current.consecutiveFailures + 1

        val health = if (failures >= failureThreshold) {
            NodeHealth.UNAVAILABLE
        } else {
            NodeHealth.SUSPECT
        }

        statuses[nodeId] = current.copy(
            health = health,
            consecutiveFailures = failures,
            lastFailureAtMillis = System.currentTimeMillis()
        )
    }

    @Synchronized
    fun getStatus(nodeId: String): NodeHealthStatus {
        return statuses[nodeId]
            ?: throw IllegalArgumentException(
                "Unknown node: $nodeId"
            )
    }

    @Synchronized
    fun getAllStatuses(): List<NodeHealthStatus> {
        return statuses.values.toList()
    }

    @Synchronized
    fun removeNode(nodeId: String): Boolean {
        return statuses.remove(nodeId) != null
    }
}