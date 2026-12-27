
package com.example.cache.expiration

import com.example.cache.core.CacheEntry
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExpirationManagerTest {

    private val manager = ExpirationManager<String>()

    @Test
    fun `should not expire entry without TTL`() {
        val entry = CacheEntry(
            value = "value",
            expiresAt = null
        )

        assertFalse(manager.isExpired(entry))
    }

    @Test
    fun `should identify expired entry`() {
        val entry = CacheEntry(
            value = "value",
            expiresAt = System.nanoTime() - 1_000_000
        )

        assertTrue(manager.isExpired(entry))
    }

    @Test
    fun `should identify non expired entry`() {
        val entry = CacheEntry(
            value = "value",
            expiresAt = System.nanoTime() + 10_000_000_000
        )

        assertFalse(manager.isExpired(entry))
    }

    @Test
    fun `should find expired entries`() {
        val entries = mapOf(
            "A" to CacheEntry(
                "A",
                System.nanoTime() - 1_000_000
            ),
            "B" to CacheEntry(
                "B",
                null
            ),
            "C" to CacheEntry(
                "C",
                System.nanoTime() - 1_000_000
            )
        )

        val expired = manager.findExpiredEntries(entries)

        assertTrue(expired.contains("A"))
        assertTrue(expired.contains("C"))
        assertFalse(expired.contains("B"))
    }

    @Test
    fun `should return empty list when no entries expired`() {
        val entries = mapOf(
            "A" to CacheEntry("A", null),
            "B" to CacheEntry(
                "B",
                System.nanoTime() + 10_000_000_000
            )
        )

        assertTrue(manager.findExpiredEntries(entries).isEmpty())
    }
}
