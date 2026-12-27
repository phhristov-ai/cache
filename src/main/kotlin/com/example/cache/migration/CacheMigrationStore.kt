package com.example.cache.migration

interface CacheMigrationStore {

    fun exportEntries(
        afterKey: String?,
        limit: Int
    ): List<CacheEntryTransfer>

    fun importEntries(
        entries: List<CacheEntryTransfer>
    )
}