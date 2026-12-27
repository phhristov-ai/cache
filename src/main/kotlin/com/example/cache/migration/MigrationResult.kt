package com.example.cache.migration

data class MigrationResult(
    val sourceNodeId: String,
    val destinationNodeId: String,
    val status: MigrationStatus,
    val migratedEntries: Int,
    val batchesTransferred: Int,
    val errorMessage: String? = null
)