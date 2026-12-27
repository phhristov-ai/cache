
package com.example.cache.persistence

import kotlinx.serialization.Serializable

@Serializable
data class CacheSnapshot(
    val version: Int = 1,
    val createdAtMillis: Long,
    val entries: List<CacheEntrySnapshot>
)
