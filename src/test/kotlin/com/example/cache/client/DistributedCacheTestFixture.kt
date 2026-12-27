package com.example.cache.client

import com.example.cache.cluster.CacheClusterFactory
import com.example.cache.cluster.CacheNode
import com.example.cache.migration.CacheMigrationHandler
import com.example.cache.migration.CacheMigrationServer
import com.example.cache.server.CacheRequestHandler
import com.example.cache.server.CacheServer
import com.example.cache.storage.InMemoryCache

class DistributedCacheTestFixture(
    nodeCount: Int = 3,
    private val maxSize: Int = 1_000
) : AutoCloseable {

    private data class NodeRuntime(
        val node: CacheNode,
        val cache: InMemoryCache,
        var server: CacheServer,
        var migrationServer: CacheMigrationServer
    )

    private val runtimes = mutableListOf<NodeRuntime>()

    val nodes: List<CacheNode>
        get() = runtimes.map { it.node }

    init {
        require(nodeCount > 0) {
            "At least one node is required"
        }

        try {
            repeat(nodeCount) { index ->

                val cache = InMemoryCache(
                    maxSize = maxSize
                )

                val server = CacheServer(
                    requestHandler = CacheRequestHandler(cache),
                    port = 0
                )

                var migrationServer: CacheMigrationServer? = null

                try {
                    server.start()

                    migrationServer = CacheMigrationServer(
                        requestHandler = CacheMigrationHandler(cache),
                        host = "127.0.0.1",
                        port = 0
                    )

                    migrationServer.start()

                    val node = CacheNode(
                        id = "node-${index + 1}",
                        host = "127.0.0.1",
                        port = server.boundPort,
                        migrationPort = migrationServer.boundPort
                    )

                    runtimes.add(
                        NodeRuntime(
                            node = node,
                            cache = cache,
                            server = server,
                            migrationServer = migrationServer
                        )
                    )

                } catch (exception: Exception) {
                    runCatching { migrationServer?.close() }
                    runCatching { server.close() }
                    runCatching { cache.close() }
                    throw exception
                }
            }

        } catch (exception: Exception) {
            close()
            throw exception
        }
    }

    fun getNode(id: String): CacheNode {
        return runtimes.firstOrNull {
            it.node.id == id
        }?.node ?: throw IllegalArgumentException(
            "Unknown node: $id"
        )
    }

    fun createClient(nodeId: String): CacheClient {
        val node = getNode(nodeId)

        return CacheClient(
            host = node.host,
            port = node.port
        )
    }

    fun createDistributedCache(
        connectionsPerNode: Int = 4,
        replicationFactor: Int = 1
    ): DistributedCache {
        return CacheClusterFactory.create(
            nodes = nodes,
            connectionsPerNode = connectionsPerNode,
            replicationFactor = replicationFactor
        )
    }

    fun stopNode(nodeId: String) {
        val runtime = runtimes.firstOrNull {
            it.node.id == nodeId
        } ?: error("Unknown node: $nodeId")

        runtime.migrationServer.close()
        runtime.server.close()
    }

    fun restartNode(nodeId: String) {
        val runtime = runtimes.firstOrNull {
            it.node.id == nodeId
        } ?: error("Unknown node: $nodeId")

        runtime.server = CacheServer(
            requestHandler = CacheRequestHandler(runtime.cache),
            host = runtime.node.host,
            port = runtime.node.port
        )

        runtime.migrationServer = CacheMigrationServer(
            requestHandler = CacheMigrationHandler(runtime.cache),
            host = runtime.node.host,
            port = runtime.node.migrationPort
        )

        runtime.server.start()
        runtime.migrationServer.start()
    }

    override fun close() {
        runtimes.asReversed().forEach { runtime ->
            runCatching { runtime.migrationServer.close() }
            runCatching { runtime.server.close() }
            runCatching { runtime.cache.close() }
        }

        runtimes.clear()
    }
}