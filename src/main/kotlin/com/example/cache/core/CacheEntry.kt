package com.example.cache.core

data class CacheEntry(
    val value: String,
    val expiresAt: Long?
)