
package com.example.cache.persistence

interface SnapshotStore {

    fun save(snapshot: CacheSnapshot)

    fun load(): CacheSnapshot?
}
