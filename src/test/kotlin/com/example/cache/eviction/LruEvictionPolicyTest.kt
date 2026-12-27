
package com.example.cache.eviction

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class LruEvictionPolicyTest {

    private lateinit var policy: LruEvictionPolicy<String>

    @BeforeEach
    fun setUp() {
        policy = LruEvictionPolicy()
    }

    @Test
    fun `first inserted key should be eviction candidate`() {
        policy.recordInsertion("A")
        policy.recordInsertion("B")
        policy.recordInsertion("C")

        assertEquals("A", policy.selectVictim())
    }

    @Test
    fun `accessing key should update its access order`() {
        policy.recordInsertion("A")
        policy.recordInsertion("B")
        policy.recordInsertion("C")

        policy.recordAccess("A")

        assertEquals("B", policy.selectVictim())
    }

    @Test
    fun `inserting existing key should update its access order`() {
        policy.recordInsertion("A")
        policy.recordInsertion("B")
        policy.recordInsertion("C")

        policy.recordInsertion("A")

        assertEquals("B", policy.selectVictim())
    }

    @Test
    fun `removing key should remove it from eviction tracking`() {
        policy.recordInsertion("A")
        policy.recordInsertion("B")
        policy.recordInsertion("C")

        policy.recordRemoval("A")

        assertEquals("B", policy.selectVictim())
    }

    @Test
    fun `selectVictim should return null when policy is empty`() {
        assertNull(policy.selectVictim())
    }

    @Test
    fun `removing missing key should not affect eviction order`() {
        policy.recordInsertion("A")
        policy.recordInsertion("B")

        policy.recordRemoval("C")

        assertEquals("A", policy.selectVictim())
    }
}
