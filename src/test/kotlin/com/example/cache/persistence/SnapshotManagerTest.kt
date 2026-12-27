
package com.example.cache.persistence

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class SnapshotManagerTest {

    @Test
    fun `should reject unsupported snapshot version`() {
        val store = object : SnapshotStore {

            override fun save(snapshot: CacheSnapshot) = Unit

            override fun load() = CacheSnapshot(
                version = 99,
                createdAtMillis = 1000,
                entries = emptyList()
            )
        }

        val manager = SnapshotManager(store)

        assertThrows(IllegalArgumentException::class.java) {
            manager.load()
        }
    }

    @Test
    fun `should return null when no snapshot exists`() {
        val store = object : SnapshotStore {

            override fun save(snapshot: CacheSnapshot) = Unit

            override fun load(): CacheSnapshot? = null
        }

        val manager = SnapshotManager(store)

        assertEquals(null, manager.load())
    }
}
