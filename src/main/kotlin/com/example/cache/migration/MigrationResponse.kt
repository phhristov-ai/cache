package com.example.cache.migration

import kotlinx.serialization.Serializable

@Serializable
sealed class MigrationResponse {

    @Serializable
    data class Entries(
        val entries: List<CacheEntryTransfer>
    ) : MigrationResponse()

    @Serializable
    data class ImportResult(
        val imported: Int
    ) : MigrationResponse()

    @Serializable
    data object Pong : MigrationResponse()

    @Serializable
    data class Error(
        val message: String
    ) : MigrationResponse()
}