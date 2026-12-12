package com.doxaiz.netoptimizer.core.cellular

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.util.concurrent.Semaphore

/** A cancelled poll can remain inside a vendor call; retain its slot until it actually returns. */
internal class BoundedSignalPolls(maxOutstanding: Int, private val retryMs: Long = 1_000) {
    private val slots = Semaphore(maxOutstanding.also { require(it > 0) })
    init { require(retryMs > 0) }

    suspend fun <T> run(poll: suspend () -> T): T {
        while (!slots.tryAcquire()) delay(retryMs)
        try {
            currentCoroutineContext().ensureActive()
            val result = poll()
            currentCoroutineContext().ensureActive()
            return result
        } finally {
            slots.release()
        }
    }
}
