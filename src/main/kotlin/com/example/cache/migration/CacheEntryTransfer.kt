package com.example.cache.migration

import kotlinx.serialization.Serializable

@Serializable
data class CacheEntryTransfer(
    val key: String,
    val value: String,
    val remainingTtlMillis: Long?
)