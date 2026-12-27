package com.example.cache.cluster

data class CacheNode(
    val id: String,
    val host: String,
    val port: Int,
    val migrationPort: Int
) {
    init {
        require(id.isNotBlank()) {
            "Node ID cannot be blank"
        }

        require(host.isNotBlank()) {
            "Host cannot be blank"
        }

        require(port in 1..65535) {
            "Invalid port: $port"
        }

        require(migrationPort in 1..65535) {
            "Invalid port: $migrationPort"
        }
    }
}