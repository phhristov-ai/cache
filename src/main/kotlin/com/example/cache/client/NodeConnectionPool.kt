
package com.example.cache.client

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

class NodeConnectionPool(
    private val host: String,
    private val port: Int,
    poolSize: Int = 4,
    private val connectTimeoutMillis: Int = 3_000,
    private val socketTimeoutMillis: Int = 5_000
) : AutoCloseable {

    private val connections: ArrayBlockingQueue<CacheClient>

    private val permits: Semaphore

    private val lifecycleLock = ReentrantReadWriteLock(true)

    private val closed = AtomicBoolean(false)

    init {
        require(poolSize > 0) {
            "Pool size must be positive"
        }

        connections = ArrayBlockingQueue(poolSize)
        permits = Semaphore(poolSize, true)

        val createdClients = mutableListOf<CacheClient>()

        try {
            repeat(poolSize) {
                createdClients.add(createClient())
            }

            createdClients.forEach {
                check(connections.offer(it))
            }

        } catch (exception: Exception) {
            createdClients.forEach {
                runCatching { it.close() }
            }

            throw exception
        }
    }

    private fun createClient(): CacheClient {
        return try {
            CacheClient(
                host = host,
                port = port,
                connectTimeoutMillis = connectTimeoutMillis,
                socketTimeoutMillis = socketTimeoutMillis
            )
        } catch (exception: Exception) {
            throw CacheClientException(
                "Failed to connect to cache node $host:$port",
                exception
            )
        }
    }

    fun <T> withClient(
        operation: (CacheClient) -> T
    ): T = lifecycleLock.read {

        check(!closed.get()) {
            "NodeConnectionPool is closed"
        }

        permits.acquire()

        var client: CacheClient? = null
        var reusable = true

        try {
            // Reuse a healthy connection or create a replacement.
            val borrowed = connections.poll() ?: createClient()

            client = borrowed

            operation(borrowed)

        } catch (exception: CacheClientException) {
            // Communication failed. Never return this connection.
            reusable = false
            throw exception

        } finally {
            client?.let {
                if (reusable && !closed.get()) {
                    check(connections.offer(it)) {
                        "Failed to return connection to pool"
                    }
                } else {
                    runCatching { it.close() }
                }
            }

            permits.release()
        }
    }

    override fun close() {
        lifecycleLock.write {

            if (!closed.compareAndSet(false, true)) {
                return
            }

            while (true) {
                val client = connections.poll() ?: break

                runCatching {
                    client.close()
                }
            }
        }
    }
}
