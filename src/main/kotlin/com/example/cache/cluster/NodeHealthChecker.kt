package com.example.cache.cluster

import com.example.cache.client.NodeConnectionPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

class NodeHealthChecker(
    private val pools: Map<String, NodeConnectionPool>,
    private val healthMonitor: NodeHealthMonitor,
    private val intervalMillis: Long = 2_000
) : AutoCloseable {

    private val scope = CoroutineScope(Dispatchers.IO)

    private val running = AtomicBoolean(false)

    private val jobs = ConcurrentHashMap<String, Job>()

    init {
        require(intervalMillis > 0) {
            "Health check interval must be positive"
        }
    }

    fun start() {
        check(running.compareAndSet(false, true)) {
            "Health checker is already running"
        }

        pools.forEach { (nodeId, pool) ->
            jobs[nodeId] = scope.launch {
                while (isActive) {
                    checkNode(nodeId, pool)
                    delay(intervalMillis.milliseconds)
                }
            }
        }
    }

    private fun checkNode(
        nodeId: String,
        pool: NodeConnectionPool
    ) {
        try {
            val healthy = pool.withClient { client ->
                client.ping()
            }

            if (healthy) {
                healthMonitor.recordSuccess(nodeId)
            } else {
                healthMonitor.recordFailure(nodeId)
            }

        } catch (_: Exception) {
            healthMonitor.recordFailure(nodeId)
        }
    }

    override fun close() {
        running.set(false)
        scope.cancel()
        jobs.clear()
    }
}