
package com.example.cache.expiration

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class ExpirationScheduler(
    private val scope: CoroutineScope,
    private val intervalMillis: Long,
    private val cleanup: () -> Unit
) {

    private var job: Job? = null

    init {
        require(intervalMillis > 0) {
            "Cleanup interval must be greater than zero"
        }
    }

    @Synchronized
    fun start() {
        if (job?.isActive == true) {
            return
        }

        job = scope.launch {
            while (isActive) {
                delay(intervalMillis.milliseconds)

                try {
                    cleanup()
                } catch (exception: CancellationException) {
                    throw exception
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
    }

    val isRunning: Boolean
        get() = job?.isActive == true
}
