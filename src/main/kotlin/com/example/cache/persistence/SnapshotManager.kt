package com.example.cache.persistence

class SnapshotManager(
    private val snapshotStore: SnapshotStore
) {

    fun save(snapshot: CacheSnapshot) {
        snapshotStore.save(snapshot)
    }

    fun load(): CacheSnapshot? {
        val snapshot = snapshotStore.load() ?: return null

        require(snapshot.version == 1) {
            "Unsupported snapshot version: ${snapshot.version}"
        }

        return snapshot
    }
}