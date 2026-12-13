package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class BoundedTrafficQueriesTest {
    @Test fun cancellationKeepsSlotUntilQueryAndCleanupReallyFinish() = runBlocking {
        val runner = BoundedTrafficQueries(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val cleaning = CountDownLatch(1)
        val cleanupRelease = CountDownLatch(1)
        val published = AtomicInteger()
        val job = launch {
            runner.run(onFull = { "busy" }) {
                try {
                    entered.countDown(); check(release.await(10, TimeUnit.SECONDS))
                    currentCoroutineContext().ensureActive()
                    "late"
                } finally {
                    cleaning.countDown(); check(cleanupRelease.await(10, TimeUnit.SECONDS))
                }
            }
            published.incrementAndGet()
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            repeat(100) { assertEquals("busy", runner.run(onFull = { "busy" }, work = { fail("unexpected"); "bad" })) }
            release.countDown()
            assertTrue(withContext(Dispatchers.IO) { cleaning.await(5, TimeUnit.SECONDS) })
            repeat(100) { assertEquals("busy", runner.run(onFull = { "busy" }, work = { fail("unexpected"); "bad" })) }
            assertEquals(0, published.get())
        } finally { release.countDown(); cleanupRelease.countDown() }
        withTimeout(5_000) { while (!runner.run(onFull = { false }, work = { true })) delay(10) }
        assertEquals(0, published.get())
    }

    @Test fun slotIsReleasedBeforeResultAndExceptionsPropagate() = runBlocking {
        val runner = BoundedTrafficQueries(1)
        repeat(1_000) { assertEquals("ok", runner.run(onFull = { "busy" }, work = { "ok" })) }
        try { runner.run(onFull = { "busy" }, work = { throw IllegalStateException("failure") }); fail("expected error") }
        catch (expected: IllegalStateException) { assertEquals("failure", expected.message) }
        assertEquals("ok", runner.run(onFull = { "busy" }, work = { "ok" }))
    }
}
