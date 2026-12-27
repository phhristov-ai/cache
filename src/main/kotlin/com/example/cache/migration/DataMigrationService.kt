package com.example.cache.migration

import com.example.cache.cluster.CacheNode

class DataMigrationService(
    private val batchSize: Int = 100,
    private val connectTimeoutMillis: Int = 3_000,
    private val socketTimeoutMillis: Int = 10_000
) {

    init {
        require(batchSize > 0) {
            "Batch size must be positive"
        }
    }

    fun migrate(
        source: CacheNode,
        destination: CacheNode,
        shouldMigrate: (String) -> Boolean = { true }
    ): MigrationResult {

        require(source.id != destination.id) {
            "Source and destination must be different"
        }

        var migratedEntries = 0
        var batchesTransferred = 0

        return try {

            MigrationClient(
                host = source.host,
                port = source.migrationPort,
                connectTimeoutMillis = connectTimeoutMillis,
                socketTimeoutMillis = socketTimeoutMillis
            ).use { sourceClient ->

                MigrationClient(
                    host = destination.host,
                    port = destination.migrationPort,
                    connectTimeoutMillis = connectTimeoutMillis,
                    socketTimeoutMillis = socketTimeoutMillis
                ).use { destinationClient ->

                    check(sourceClient.ping()) {
                        "Source migration server is unavailable"
                    }

                    check(destinationClient.ping()) {
                        "Destination migration server is unavailable"
                    }

                    var afterKey: String? = null

                    while (true) {

                        val entries = sourceClient.exportEntries(
                            afterKey = afterKey,
                            limit = batchSize
                        )

                        if (entries.isEmpty()) {
                            break
                        }

                        val entriesToMigrate = entries.filter {
                            shouldMigrate(it.key)
                        }

                        if (entriesToMigrate.isNotEmpty()) {

                            val imported = destinationClient.importEntries(
                                entriesToMigrate
                            )

                            check(imported == entriesToMigrate.size) {
                                "Import count mismatch"
                            }

                            migratedEntries += imported
                            batchesTransferred++
                        }

                        // Always advance using the last exported entry.
                        afterKey = entries.last().key

                        if (entries.size < batchSize) {
                            break
                        }
                    }
                }
            }

            MigrationResult(
                sourceNodeId = source.id,
                destinationNodeId = destination.id,
                status = MigrationStatus.COMPLETED,
                migratedEntries = migratedEntries,
                batchesTransferred = batchesTransferred
            )

        } catch (exception: Exception) {

            MigrationResult(
                sourceNodeId = source.id,
                destinationNodeId = destination.id,
                status = MigrationStatus.FAILED,
                migratedEntries = migratedEntries,
                batchesTransferred = batchesTransferred,
                errorMessage = exception.message
                    ?: "Unknown migration error"
            )
        }
    }
}