package com.example.cache.partitioning

import com.example.cache.cluster.CacheNode
import java.util.TreeMap

class ConsistentHashRing(
    private val hashFunction: HashFunction = Sha256HashFunction(),
    private val virtualNodesPerNode: Int = 100
) {

    private val ring =
        TreeMap<Long, MutableList<VirtualNode>>()

    private val nodes =
        mutableMapOf<String, CacheNode>()

    init {
        require(virtualNodesPerNode > 0) {
            "Virtual nodes per physical node must be positive"
        }
    }

    @Synchronized
    fun addNode(node: CacheNode) {
        require(node.id !in nodes) {
            "Node already exists: ${node.id}"
        }

        val virtualNodes = (0 until virtualNodesPerNode).map { index ->
            val hash = hashFunction.hash("${node.id}#$index")

            VirtualNode(
                node = node,
                replicaIndex = index,
                hash = hash
            )
        }

        nodes[node.id] = node

        virtualNodes.forEach { virtualNode ->
            ring.getOrPut(virtualNode.hash) {
                mutableListOf()
            }.add(virtualNode)
        }

        // Make hash-collision handling deterministic.
        ring.values.forEach { bucket ->
            bucket.sortWith(
                compareBy<VirtualNode> { it.node.id }
                    .thenBy { it.replicaIndex }
            )
        }
    }

    @Synchronized
    fun removeNode(nodeId: String): Boolean {
        if (nodes.remove(nodeId) == null) {
            return false
        }

        val iterator = ring.entries.iterator()

        while (iterator.hasNext()) {
            val entry = iterator.next()

            entry.value.removeAll {
                it.node.id == nodeId
            }

            if (entry.value.isEmpty()) {
                iterator.remove()
            }
        }

        return true
    }

    @Synchronized
    fun getNode(key: String): CacheNode? {
        if (ring.isEmpty()) {
            return null
        }

        val hash = hashFunction.hash(key)

        // Find the first virtual node clockwise.
        val entry = ring.ceilingEntry(hash)
            ?: ring.firstEntry()

        return entry.value.first().node
    }

    @Synchronized
    fun getNodes(): List<CacheNode> {
        return nodes.values.toList()
    }

    @Synchronized
    fun size(): Int {
        return nodes.size
    }

    @Synchronized
    fun virtualNodeCount(): Int {
        return ring.values.sumOf { it.size }
    }

    @Synchronized
    fun copy(): ConsistentHashRing {
        val copy = ConsistentHashRing(
            hashFunction = hashFunction,
            virtualNodesPerNode = virtualNodesPerNode
        )

        nodes.values.forEach(copy::addNode)

        return copy
    }

    @Synchronized
    fun getNodesForKey(
        key: String,
        replicaCount: Int
    ): List<CacheNode> {

        require(replicaCount > 0) {
            "Replica count must be positive"
        }

        if (ring.isEmpty()) {
            return emptyList()
        }

        val result = LinkedHashMap<String, CacheNode>()

        val hash = hashFunction.hash(key)

        // Start at the first virtual node clockwise.
        val entries = ring.tailMap(hash, true).values +
                ring.headMap(hash, false).values

        for (bucket in entries) {
            for (virtualNode in bucket) {

                result.putIfAbsent(
                    virtualNode.node.id,
                    virtualNode.node
                )

                if (result.size == replicaCount ||
                    result.size == nodes.size
                ) {
                    return result.values.toList()
                }
            }
        }

        return result.values.toList()
    }
}