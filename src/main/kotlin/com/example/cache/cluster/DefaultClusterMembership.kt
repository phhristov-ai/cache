package com.example.cache.cluster

class DefaultClusterMembership(
    initialNodes: Collection<CacheNode> = emptyList()
) : ClusterMembership {

    private val nodes = LinkedHashMap<String, CacheNode>()

    init {
        initialNodes.forEach(::addNode)
    }

    @Synchronized
    override fun addNode(node: CacheNode) {
        require(node.id.isNotBlank()) {
            "Node ID cannot be blank"
        }

        require(node.host.isNotBlank()) {
            "Node host cannot be blank"
        }

        require(node.port in 1..65535) {
            "Invalid node port: ${node.port}"
        }

        require(!nodes.containsKey(node.id)) {
            "Node already exists: ${node.id}"
        }

        require(nodes.values.none {
            it.host == node.host && it.port == node.port
        }) {
            "A node with this host and port already exists"
        }

        nodes[node.id] = node
    }

    @Synchronized
    override fun removeNode(nodeId: String): CacheNode? {
        return nodes.remove(nodeId)
    }

    @Synchronized
    override fun getNode(nodeId: String): CacheNode? {
        return nodes[nodeId]
    }

    @Synchronized
    override fun getNodes(): List<CacheNode> {
        return nodes.values.toList()
    }
}