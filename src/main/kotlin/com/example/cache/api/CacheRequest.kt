package com.example.cache.api

import kotlinx.serialization.Serializable

@Serializable
sealed class CacheRequest {

    @Serializable
    data class Put(
        val key: String,
        val value: String,
        val ttlMillis: Long? = null
    ) : CacheRequest()

    @Serializable
    data class Get(
        val key: String
    ) : CacheRequest()

    @Serializable
    data class Delete(
        val key: String
    ) : CacheRequest()

    @Serializable
    data class Exists(
        val key: String
    ) : CacheRequest()

    @Serializable
    data object Ping : CacheRequest()

    @Serializable
    data object Stats : CacheRequest()
}