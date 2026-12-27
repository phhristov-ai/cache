package com.example.cache.persistence

import kotlinx.serialization.Serializable

@Serializable
data class CacheEntrySnapshot(
    val key: String,
    val value: String,
    val remainingTtlMillis: Long?
)