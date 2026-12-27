
package com.example.cache.eviction

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LfuEvictionPolicyTest {

    @Test
    fun `should return null when policy is empty`() {
        val policy = LfuEvictionPolicy<String>()

        assertNull(policy.selectVictim())
    }

    @Test
    fun `should select least frequently accessed key`() {
        val policy = LfuEvictionPolicy<String>()

        policy.recordInsertion("A")
        policy.recordInsertion("B")
        policy.recordInsertion("C")

        policy.recordAccess("A")
        policy.recordAccess("A")

        policy.recordAccess("C")

        assertEquals("B", policy.selectVictim())
    }

    @Test
    fun `should use LRU when frequencies are equal`() {
        val policy = LfuEvictionPolicy<String>()

        policy.recordInsertion("A")
        policy.recordInsertion("B")
        policy.recordInsertion("C")

        // All keys have frequency 1.
        // A was inserted first, so it is least recently used.
        assertEquals("A", policy.selectVictim())
    }

    @Test
    fun `should update access frequency`() {
        val policy = LfuEvictionPolicy<String>()

        policy.recordInsertion("A")
        policy.recordInsertion("B")

        policy.recordAccess("A")

        assertEquals("B", policy.selectVictim())
    }

    @Test
    fun `should remove key from eviction tracking`() {
        val policy = LfuEvictionPolicy<String>()

        policy.recordInsertion("A")
        policy.recordInsertion("B")

        policy.recordRemoval("A")

        assertEquals("B", policy.selectVictim())
    }

    @Test
    fun `should return null after removing all keys`() {
        val policy = LfuEvictionPolicy<String>()

        policy.recordInsertion("A")
        policy.recordInsertion("B")

        policy.recordRemoval("A")
        policy.recordRemoval("B")

        assertNull(policy.selectVictim())
    }

    @Test
    fun `should handle insertion after removing minimum frequency key`() {
        val policy = LfuEvictionPolicy<String>()

        policy.recordInsertion("A")
        policy.recordInsertion("B")

        policy.recordAccess("A")

        // B has frequency 1, A has frequency 2.
        policy.recordRemoval("B")

        policy.recordInsertion("C")

        assertEquals("C", policy.selectVictim())
    }

    @Test
    fun `should not change state when accessing unknown key`() {
        val policy = LfuEvictionPolicy<String>()

        policy.recordInsertion("A")
        policy.recordAccess("UNKNOWN")

        assertEquals("A", policy.selectVictim())
    }

    @Test
    fun `should not change state when removing unknown key`() {
        val policy = LfuEvictionPolicy<String>()

        policy.recordInsertion("A")
        policy.recordRemoval("UNKNOWN")

        assertEquals("A", policy.selectVictim())
    }

    @Test
    fun `should update frequency when inserting existing key`() {
        val policy = LfuEvictionPolicy<String>()

        policy.recordInsertion("A")
        policy.recordInsertion("B")

        // Existing key insertion behaves like access.
        policy.recordInsertion("A")

        assertEquals("B", policy.selectVictim())
    }
}
