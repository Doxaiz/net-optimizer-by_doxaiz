package com.doxaiz.netoptimizer.core.cellular

import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean

/** Limit unresolved platform callbacks across monitor instances; a timeout is not a callback. */
internal class CellRefreshSlots(limit: Int) {
    private val slots = Semaphore(limit.also { require(it > 0) })

    fun tryAcquire(): Lease? = if (slots.tryAcquire()) Lease(slots) else null

    class Lease internal constructor(private val slots: Semaphore) {
        private val released = AtomicBoolean(false)
        fun release() {
            if (released.compareAndSet(false, true)) slots.release()
        }
    }
}
