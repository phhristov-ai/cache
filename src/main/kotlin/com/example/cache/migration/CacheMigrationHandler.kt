package com.example.cache.migration

class CacheMigrationHandler(
    private val storage: CacheMigrationStore,
    private val maxBatchSize: Int = 100
) {

    init {
        require(maxBatchSize > 0) {
            "Maximum batch size must be positive"
        }
    }

    fun handle(
        request: MigrationRequest
    ): MigrationResponse {

        return try {

            when (request) {

                is MigrationRequest.ExportEntries -> {

                    require(request.limit in 1..maxBatchSize) {
                        "Invalid migration batch size"
                    }

                    MigrationResponse.Entries(
                        storage.exportEntries(
                            afterKey = request.afterKey,
                            limit = request.limit
                        )
                    )
                }

                is MigrationRequest.ImportEntries -> {

                    require(request.entries.isNotEmpty()) {
                        "Cannot import an empty batch"
                    }

                    require(request.entries.size <= maxBatchSize) {
                        "Migration batch exceeds maximum size"
                    }

                    storage.importEntries(request.entries)

                    MigrationResponse.ImportResult(
                        imported = request.entries.size
                    )
                }

                is MigrationRequest.Ping -> {
                    MigrationResponse.Pong
                }
            }

        } catch (exception: Exception) {

            MigrationResponse.Error(
                exception.message ?: "Migration operation failed"
            )
        }
    }
}