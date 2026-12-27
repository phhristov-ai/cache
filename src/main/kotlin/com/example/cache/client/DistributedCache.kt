
package com.example.cache.client

import com.example.cache.replication.ReplicationException
import com.example.cache.cluster.NodeHealthMonitor
import com.example.cache.cluster.NodeHealthStatus
import com.example.cache.cluster.CacheNode
import com.example.cache.cluster.NodeHealthChecker
import com.example.cache.core.Cache
import com.example.cache.core.CacheKey
import com.example.cache.core.CacheStats
import com.example.cache.partitioning.NodeRouter
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

class DistributedCache(
    private val router: NodeRouter,
    nodes: Collection<CacheNode>,
    connectionsPerNode: Int = 4,
    connectTimeoutMillis: Int = 3_000,
    socketTimeoutMillis: Int = 5_000,
    private val replicationFactor: Int = 1
) : Cache, AutoCloseable {

    private val pools: Map<String, NodeConnectionPool>

    private val closed = AtomicBoolean(false)

    private val lifecycleLock = ReentrantReadWriteLock()

    private val healthMonitor: NodeHealthMonitor = NodeHealthMonitor()

    private val healthChecker: NodeHealthChecker

    init {
        require(nodes.isNotEmpty()) {
            "At least one cache node is required"
        }

        require(nodes.map { it.id }.distinct().size == nodes.size) {
            "Duplicate node IDs are not allowed"
        }

        require(connectionsPerNode > 0) {
            "Connections per node must be positive"
        }

        require(replicationFactor > 0) {
            "Replication factor must be positive"
        }

        val createdPools = mutableMapOf<String, NodeConnectionPool>()

        try {
            nodes.forEach { node ->
                createdPools[node.id] = NodeConnectionPool(
                    host = node.host,
                    port = node.port,
                    poolSize = connectionsPerNode,
                    connectTimeoutMillis = connectTimeoutMillis,
                    socketTimeoutMillis = socketTimeoutMillis
                )
                healthMonitor.registerNode(node.id)
            }

            pools = createdPools.toMap()

        } catch (exception: Exception) {
            createdPools.values.forEach {
                runCatching { it.close() }
            }

            throw exception
        }

        healthChecker = NodeHealthChecker(
            pools = pools,
            healthMonitor = healthMonitor,
            intervalMillis = 2_000
        )

        healthChecker.start()
    }

    override fun put(
        key: CacheKey,
        value: String,
        ttlMillis: Long?
    ) = lifecycleLock.read {

        check(!closed.get()) {
            "DistributedCache is closed"
        }

        val owners = router.routeAll(
            key,
            replicationFactor
        )

        val primary = owners.first()

        // Write to primary first.
        executeOnNode(primary) { client ->
            client.put(key, value, ttlMillis)
        }

        // Then synchronously replicate to the other nodes.
        val failedNodes = mutableListOf<String>()

        owners.drop(1).forEach { replica ->

            try {
                executeOnNode(replica) { client ->
                    client.put(key, value, ttlMillis)
                }
            } catch (_: Exception) {
                failedNodes.add(replica.id)
            }
        }

        if (failedNodes.isNotEmpty()) {
            throw ReplicationException(
                message = "Replication failed on nodes: $failedNodes",
                failedNodeIds = failedNodes
            )
        }
    }

    override fun delete(key: CacheKey): Boolean =
        lifecycleLock.read {

            check(!closed.get()) {
                "DistributedCache is closed"
            }

            val owners = router.routeAll(
                key,
                replicationFactor
            )

            val primary = owners.first()

            val primaryResult = executeOnNode(primary) { client ->
                client.delete(key)
            }

            val failedNodes = mutableListOf<String>()

            owners.drop(1).forEach { replica ->

                try {
                    executeOnNode(replica) { client ->
                        client.delete(key)
                    }
                } catch (_: Exception) {
                    failedNodes.add(replica.id)
                }
            }

            if (failedNodes.isNotEmpty()) {
                throw ReplicationException(
                    message = "Deletion replication failed on nodes: $failedNodes",
                    failedNodeIds = failedNodes
                )
            }

            primaryResult
        }

    override fun get(key: CacheKey): String? {
        return executeOnNode(key) { client ->
            client.get(key)
        }
    }

    override fun exists(key: CacheKey): Boolean {
        return executeOnNode(key) { client ->
            client.exists(key)
        }
    }

    override fun stats(): CacheStats = lifecycleLock.read {
        check(!closed.get()) {
            "DistributedCache is closed"
        }

        val nodeStats = pools.values.map { pool ->
            pool.withClient { client ->
                client.stats()
            }
        }

        CacheStats(
            hits = nodeStats.sumOf { it.hits },
            misses = nodeStats.sumOf { it.misses },
            evictions = nodeStats.sumOf { it.evictions },
            size = nodeStats.sumOf { it.size }
        )
    }

    private fun <T> executeOnNode(
        key: CacheKey,
        operation: (CacheClient) -> T
    ): T {
        return executeOnNode(
            router.route(key),
            operation
        )
    }

    private fun <T> executeOnNode(
        node: CacheNode,
        operation: (CacheClient) -> T
    ): T {

        val pool = pools[node.id]
            ?: throw IllegalStateException(
                "No connection pool configured for node: ${node.id}"
            )

        try {
            val result = pool.withClient(operation)

            healthMonitor.recordSuccess(node.id)

            return result

        } catch (exception: CacheClientException) {

            healthMonitor.recordFailure(node.id)

            throw exception
        }
    }

    fun getNodeHealth(nodeId: String): NodeHealthStatus {
        return healthMonitor.getStatus(nodeId)
    }

    fun getAllNodeHealth(): List<NodeHealthStatus> {
        return healthMonitor.getAllStatuses()
    }

    override fun close() {
        lifecycleLock.write {

            if (!closed.compareAndSet(false, true)) {
                return
            }

            healthChecker.close()

            pools.values.forEach { pool ->
                runCatching { pool.close() }
            }

            pools.values.forEach { pool ->
                runCatching {
                    pool.close()
                }
            }
        }
    }
}
