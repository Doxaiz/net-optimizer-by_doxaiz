package com.doxaiz.netoptimizer.core.cellular

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class BoundedSignalPollsTest {
    @Test fun blockedCancelledPollsKeepSlotsUntilTheyActuallyReturn() = runBlocking {
        val polls = BoundedSignalPolls(2, retryMs = 10)
        val entered = CountDownLatch(2)
        val release = CountDownLatch(1)
        val published = AtomicInteger()
        val jobs = List(2) {
            launch(Dispatchers.IO) {
                polls.run {
                    entered.countDown()
                    check(release.await(10, TimeUnit.SECONDS))
                }
                published.incrementAndGet()
            }
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            jobs.forEach { it.cancel() }
            val waitingStarted = AtomicInteger()
            val waiting = launch(Dispatchers.IO) { polls.run { waitingStarted.incrementAndGet() } }
            delay(100)
            assertEquals(0, waitingStarted.get())
            withTimeout(2_000) { waiting.cancelAndJoin() }
            assertEquals(0, published.get())
        } finally { release.countDown() }
        withTimeout(5_000) { jobs.forEach { it.join() } }
        assertEquals("fresh", withTimeout(5_000) { polls.run { "fresh" } })
        assertEquals(0, published.get())
    }

    @Test fun failuresAndWaitingCancellationDoNotLeakCapacity() = runBlocking {
        val polls = BoundedSignalPolls(1, retryMs = 10)
        try {
            polls.run { throw IllegalStateException("failed") }
            fail("expected exception")
        } catch (e: IllegalStateException) { assertEquals("failed", e.message) }
        repeat(100) { assertEquals(1, polls.run { 1 }) }
    }

    @Test fun invalidLimitsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { BoundedSignalPolls(0) }
        assertThrows(IllegalArgumentException::class.java) { BoundedSignalPolls(1, 0) }
    }
}
