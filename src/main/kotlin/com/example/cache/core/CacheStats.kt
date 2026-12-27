package com.example.cache.core

data class CacheStats(
    val hits: Long,
    val misses: Long,
    val evictions: Long,
    val size: Int
) {
    val hitRate: Double
        get() {
            val totalRequests = hits + misses

            return if (totalRequests == 0L) {
                0.0
            } else {
                hits.toDouble() / totalRequests
            }
        }
}