package com.doxaiz.netoptimizer.core.cellular

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CellRefreshSlotsTest {
    @Test fun timeoutAndRestartCannotFreeOutstandingRequests() {
        val slots = CellRefreshSlots(2)
        val firstGate = CellRefreshGate<String>()
        firstGate.start()
        val oldLease = slots.tryAcquire()!!
        val first = firstGate.tryStart(0)!!
        firstGate.stop(); firstGate.start()
        val laterLease = slots.tryAcquire()!!
        val second = firstGate.tryStart(45_000)!!
        repeat(1_000) { assertNull(slots.tryAcquire()) }
        firstGate.complete(first, "late", 45_000)
        oldLease.release()
        assertNull(firstGate.take())
        val next = slots.tryAcquire()!!
        oldLease.release() // duplicate callback or exception after synchronous callback
        assertNull(slots.tryAcquire())
        firstGate.complete(second, "current", 45_000)
        laterLease.release()
        assertEquals("current", firstGate.take())
        next.release()
        assertNotNull(slots.tryAcquire())
        assertNotNull(slots.tryAcquire())
        assertNull(slots.tryAcquire())
    }

    @Test fun duplicateConcurrentReleaseCannotExceedCapacity() {
        val slots = CellRefreshSlots(1)
        val lease = slots.tryAcquire()!!
        val pool = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        try {
            val tasks = (0 until 100).map { pool.submit { start.await(); lease.release() } }
            start.countDown()
            tasks.forEach { it.get(5, TimeUnit.SECONDS) }
            val only = slots.tryAcquire()!!
            assertNull(slots.tryAcquire())
            only.release()
        } finally { pool.shutdownNow() }
    }
}
