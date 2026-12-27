package com.example.cache.migration

import kotlinx.serialization.Serializable

@Serializable
sealed class MigrationRequest {

    @Serializable
    data class ExportEntries(
        val afterKey: String? = null,
        val limit: Int = 100
    ) : MigrationRequest()

    @Serializable
    data class ImportEntries(
        val entries: List<CacheEntryTransfer>
    ) : MigrationRequest()

    @Serializable
    data object Ping : MigrationRequest()
}