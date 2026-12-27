
package com.example.cache.api

import kotlinx.serialization.Serializable

@Serializable
sealed class CacheResponse {

    @Serializable
    data object Success : CacheResponse()

    @Serializable
    data class Value(
        val value: String?
    ) : CacheResponse()

    @Serializable
    data class BooleanResult(
        val result: Boolean
    ) : CacheResponse()

    @Serializable
    data class Stats(
        val hits: Long,
        val misses: Long,
        val evictions: Long,
        val size: Int
    ) : CacheResponse()

    @Serializable
    data object Pong : CacheResponse()

    @Serializable
    data class Error(
        val message: String
    ) : CacheResponse()
}
