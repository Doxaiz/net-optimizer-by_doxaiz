package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class BoundedAbortRequestsTest {
    @Test fun blockedAbortsAreLimitedAndCapacityRecoversAfterTheyReturn() {
        val requests = BoundedAbortRequests(2)
        val started = CountDownLatch(2)
        val release = CountDownLatch(1)
        val completed = CountDownLatch(2)
        val unexpected = AtomicInteger()
        try {
            repeat(2) {
                assertTrue(requests.schedule {
                    try { started.countDown(); check(release.await(5, TimeUnit.SECONDS)) }
                    finally { completed.countDown() }
                })
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            repeat(100) { assertFalse(requests.schedule { unexpected.incrementAndGet() }) }
            assertEquals(0, unexpected.get())
        } finally { release.countDown() }
        assertTrue(completed.await(5, TimeUnit.SECONDS))
        val recovered = CountDownLatch(1)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!requests.schedule { recovered.countDown() }) {
            check(System.nanoTime() < deadline)
            Thread.yield()
        }
        assertTrue(recovered.await(5, TimeUnit.SECONDS))
    }

    @Test fun abortExceptionDoesNotPermanentlyConsumeCapacity() {
        val requests = BoundedAbortRequests(1)
        val started = CountDownLatch(1)
        assertTrue(requests.schedule { started.countDown(); throw IllegalStateException("failed") })
        assertTrue(started.await(5, TimeUnit.SECONDS))
        val recovered = CountDownLatch(1)
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!requests.schedule { recovered.countDown() }) {
            check(System.nanoTime() < deadline)
            Thread.yield()
        }
        assertTrue(recovered.await(5, TimeUnit.SECONDS))
    }

    @Test fun rejectsInvalidCapacity() {
        assertThrows(IllegalArgumentException::class.java) { BoundedAbortRequests(0) }
    }
}
