
package com.example.cache.expiration

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.milliseconds

class ExpirationSchedulerTest {

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `should execute cleanup periodically`() = runTest {
        var cleanupCount = 0

        val scheduler = ExpirationScheduler(
            scope = backgroundScope,
            intervalMillis = 100
        ) {
            cleanupCount++
        }

        scheduler.start()

        advanceTimeBy(100.milliseconds)
        runCurrent()

        assertEquals(1, cleanupCount)

        advanceTimeBy(100.milliseconds)
        runCurrent()

        assertEquals(2, cleanupCount)

        scheduler.stop()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `should not start multiple cleanup jobs`() = runTest {
        var cleanupCount = 0

        val scheduler = ExpirationScheduler(
            scope = backgroundScope,
            intervalMillis = 100
        ) {
            cleanupCount++
        }

        scheduler.start()
        scheduler.start()

        advanceTimeBy(100.milliseconds)
        runCurrent()

        assertEquals(1, cleanupCount)

        scheduler.stop()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `should stop cleanup execution`() = runTest {
        var cleanupCount = 0

        val scheduler = ExpirationScheduler(
            scope = backgroundScope,
            intervalMillis = 100
        ) {
            cleanupCount++
        }

        scheduler.start()

        advanceTimeBy(100.milliseconds)
        runCurrent()

        assertEquals(1, cleanupCount)

        scheduler.stop()

        advanceTimeBy(500.milliseconds)
        runCurrent()

        assertEquals(1, cleanupCount)
        assertFalse(scheduler.isRunning)
    }

    @Test
    fun `should report running state`() = runTest {
        val scheduler = ExpirationScheduler(
            scope = backgroundScope,
            intervalMillis = 100
        ) {}

        assertFalse(scheduler.isRunning)

        scheduler.start()

        assertTrue(scheduler.isRunning)

        scheduler.stop()

        assertFalse(scheduler.isRunning)
    }
}
