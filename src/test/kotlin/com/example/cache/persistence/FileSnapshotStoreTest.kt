
package com.example.cache.persistence

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class FileSnapshotStoreTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `should save and load snapshot`() {
        val store = FileSnapshotStore(
            tempDir.resolve("cache.json")
        )

        val snapshot = CacheSnapshot(
            createdAtMillis = 1000L,
            entries = listOf(
                CacheEntrySnapshot(
                    key = "user:1",
                    value = "John",
                    remainingTtlMillis = 30_000L
                ),
                CacheEntrySnapshot(
                    key = "user:2",
                    value = "Alice",
                    remainingTtlMillis = null
                )
            )
        )

        store.save(snapshot)

        assertEquals(snapshot, store.load())
    }

    @Test
    fun `should return null when snapshot does not exist`() {
        val store = FileSnapshotStore(
            tempDir.resolve("missing.json")
        )

        assertNull(store.load())
    }

    @Test
    fun `should replace existing snapshot`() {
        val store = FileSnapshotStore(
            tempDir.resolve("cache.json")
        )

        val first = CacheSnapshot(
            createdAtMillis = 1000L,
            entries = emptyList()
        )

        val second = CacheSnapshot(
            createdAtMillis = 2000L,
            entries = listOf(
                CacheEntrySnapshot(
                    key = "user:1",
                    value = "John",
                    remainingTtlMillis = null
                )
            )
        )

        store.save(first)
        store.save(second)

        assertEquals(second, store.load())
    }

    @Test
    fun `should preserve entries without TTL`() {
        val store = FileSnapshotStore(
            tempDir.resolve("cache.json")
        )

        val snapshot = CacheSnapshot(
            createdAtMillis = System.currentTimeMillis(),
            entries = listOf(
                CacheEntrySnapshot(
                    key = "permanent",
                    value = "value",
                    remainingTtlMillis = null
                )
            )
        )

        store.save(snapshot)

        val restored = store.load()

        assertEquals(
            null,
            restored?.entries?.first()?.remainingTtlMillis
        )
    }

    @Test
    fun `should fail when snapshot JSON is corrupted`() {
        val path = tempDir.resolve("cache.json")

        java.nio.file.Files.writeString(
            path,
            "this is not valid JSON"
        )

        val store = FileSnapshotStore(path)

        org.junit.jupiter.api.Assertions.assertThrows(
            kotlinx.serialization.SerializationException::class.java
        ) {
            store.load()
        }
    }

}
