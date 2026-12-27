package com.example.cache.core

interface Cache {

    fun put(key: CacheKey, value: String, ttlMillis: Long? = null)

    fun get(key: CacheKey): String?

    fun delete(key: CacheKey): Boolean

    fun exists(key: CacheKey): Boolean

    fun stats(): CacheStats

}