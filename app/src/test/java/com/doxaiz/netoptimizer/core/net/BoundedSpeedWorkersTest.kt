package com.doxaiz.netoptimizer.core.net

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

class BoundedSpeedWorkersTest {
    @Test fun cancellationReturnsButSlotsStayOccupiedUntilWorkersExit() = runBlocking {
        val workers = BoundedSpeedWorkers(2)
        val entered = CountDownLatch(2)
        val release = CountDownLatch(1)
        val cancelled = AtomicInteger()
        val published = AtomicInteger()
        val jobs = List(2) {
            launch {
                workers.run(onFull = { "busy" }, onCancel = { cancelled.incrementAndGet() }) {
                    entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); "late"
                }
                published.incrementAndGet()
            }
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { jobs.forEach { it.cancelAndJoin() } }
            assertEquals(2, cancelled.get())
            var started = false
            assertEquals("busy", workers.run(onFull = { "busy" }, onCancel = {}) { started = true; "extra" })
            assertFalse(started)
            assertEquals(0, published.get())
        } finally { release.countDown() }
        val recovered = withTimeout(5_000) {
            var value: String
            do {
                value = workers.run(onFull = { "busy" }, onCancel = {}) { "ok" }
                if (value == "busy") delay(10)
            } while (value == "busy")
            value
        }
        assertEquals("ok", recovered)
        assertEquals(0, published.get())
    }

    @Test fun exceptionPropagatesAndCapacityIsAvailableBeforeCallerResumes() = runBlocking {
        val workers = BoundedSpeedWorkers(1)
        try {
            workers.run(onFull = { "busy" }, onCancel = {}) { throw IllegalStateException("failure") }
            fail("exception must propagate")
        } catch (e: IllegalStateException) { assertEquals("failure", e.message) }
        repeat(100) {
            assertEquals("ok", workers.run(onFull = { "busy" }, onCancel = {}) { "ok" })
        }
    }

    @Test fun rejectsInvalidLimit() {
        assertThrows(IllegalArgumentException::class.java) { BoundedSpeedWorkers(0) }
    }
}
