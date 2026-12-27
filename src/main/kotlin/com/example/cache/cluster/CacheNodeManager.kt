package com.example.cache.cluster

import com.example.cache.migration.CacheMigrationHandler
import com.example.cache.migration.CacheMigrationServer
import com.example.cache.migration.CacheMigrationStore
import com.example.cache.server.CacheRequestHandler
import com.example.cache.server.CacheServer
import com.example.cache.storage.InMemoryCache
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.SmartLifecycle
import org.springframework.stereotype.Component

@Component
class CacheNodeManager(
    @Value($$"${cache.node.host:127.0.0.1}")
    private val host: String,

    @Value($$"${cache.node.ports:9000,9001,9002}")
    private val portsProperty: String,

    @Value($$"${cache.node.max-size:10000}")
    private val maxSize: Int
) : SmartLifecycle {

    private data class NodeRuntime(
        val node: CacheNode,
        val cache: InMemoryCache,
        val server: CacheServer,
        val migrationServer: CacheMigrationServer
    )

    private val nodes = mutableListOf<NodeRuntime>()

    @Volatile
    private var running = false

    override fun start() {
        check(!running) {
            "Cache nodes are already running"
        }

        val ports = portsProperty
            .split(",")
            .map { it.trim().toInt() }

        require(ports.isNotEmpty()) {
            "At least one node must be configured"
        }

        require(ports.distinct().size == ports.size) {
            "Node ports must be unique"
        }

        require(ports.all { it in 1..65535 }) {
            "Invalid node port"
        }

        require(maxSize > 0) {
            "Cache maximum size must be positive"
        }

        ports.forEachIndexed { index, port ->

            val node = CacheNode(
                id = "node-${index + 1}",
                host = host,
                port = port,
                migrationPort = port + 1000
            )

            val cache = InMemoryCache(
                maxSize = maxSize
            )

            val server = CacheServer(
                requestHandler = CacheRequestHandler(cache),
                host = host,
                port = port
            )

            val migrationServer = CacheMigrationServer(
                requestHandler = CacheMigrationHandler(
                    storage = cache as CacheMigrationStore
                ),
                host = host,
                port = node.migrationPort
            )

            try {
                server.start()
                migrationServer.start()

                nodes.add(
                    NodeRuntime(
                        node = node,
                        cache = cache,
                        server = server,
                        migrationServer = migrationServer
                    )
                )

                println(
                    "Started ${node.id} on ${node.host}:${node.port}"
                )

                println(
                    "Migration endpoint: ${node.host}:${node.migrationPort}"
                )

            } catch (exception: Exception) {
                migrationServer.close()
                server.close()
                cache.close()
                throw exception
            }
        }
    }

    fun getNodes(): List<CacheNode> {
        return nodes.map { it.node }
    }

    override fun stop() {
        stopNodes()
    }

    private fun stopNodes() {
        nodes.asReversed().forEach { runtime ->

            runCatching {
                runtime.migrationServer.close()
            }

            runCatching {
                runtime.server.close()
            }

            runCatching {
                runtime.cache.close()
            }
        }

        nodes.clear()
        running = false

        println("All cache nodes stopped")
    }

    override fun stop(callback: Runnable) {
        stop()
        callback.run()
    }

    override fun isRunning(): Boolean = running

    override fun isAutoStartup(): Boolean = true

    override fun getPhase(): Int = 0
}