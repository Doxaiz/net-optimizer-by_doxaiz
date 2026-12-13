package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class BoundedNameResolutionTest {
    @Test fun returnsValuesAndFailsClosedOnLookupError() = runBlocking {
        val resolver = BoundedNameResolution(1)
        assertEquals("address", resolver.resolve { "address" })
        var called = false
        assertNull(resolver.resolve<String> { called = true; throw IllegalStateException() })
        assertTrue("the prior call must release its slot before resuming", called)
    }

    @Test fun cancellationReturnsWithoutWaitingButKeepsTheSlotUntilSystemCallFinishes() = runBlocking {
        val resolver = BoundedNameResolution(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val latePublished = AtomicBoolean(false)
        val calledWhileFull = AtomicBoolean(false)
        val job = launch {
            resolver.resolve { entered.countDown(); check(release.await(5, TimeUnit.SECONDS)); "late" }
            latePublished.set(true)
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            assertFalse(latePublished.get())
            assertNull(resolver.resolve { calledWhileFull.set(true); "unexpected" })
            assertFalse(calledWhileFull.get())
            repeat(100) {
                try {
                    resolver.resolveWithinOrThrowWhenBusy(1_000) { error("unexpected lookup") }
                    fail("a full resolver must report capacity exhaustion")
                } catch (_: NameResolutionCapacityException) { }
            }
        } finally { release.countDown() }
        val recovered = withTimeout(5_000) {
            var value: String?
            do { value = resolver.resolve { "recovered" }; if (value == null) delay(10) } while (value == null)
            value
        }
        assertEquals("recovered", recovered)
        assertFalse(latePublished.get())
    }

    @Test fun timeoutReturnsNullButDoesNotFreeTheStillRunningSystemCall() = runBlocking {
        val resolver = BoundedNameResolution(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val pending = async {
            resolver.resolveWithin(2_000) { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); "late" }
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            assertNull(withTimeout(5_000) { pending.await() })
            var called = false
            assertNull(resolver.resolve { called = true; "unexpected" })
            assertFalse(called)
        } finally { release.countDown() }
        val recovered = withTimeout(5_000) {
            var value: String?
            do { value = resolver.resolve { "recovered" }; if (value == null) delay(10) } while (value == null)
            value
        }
        assertEquals("recovered", recovered)
    }

    @Test fun callerCancellationIsNotConvertedIntoTimeout() = runBlocking {
        val resolver = BoundedNameResolution(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val completed = AtomicBoolean(false)
        val job = launch {
            resolver.resolveWithin(30_000) { entered.countDown(); check(release.await(5, TimeUnit.SECONDS)); "late" }
            completed.set(true)
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            assertFalse(completed.get())
        } finally { release.countDown() }
    }

    @Test fun cancellationFromLookupIsNotReportedAsResolutionFailure() = runBlocking {
        val resolver = BoundedNameResolution(1)
        try {
            resolver.resolve<String> { throw CancellationException("cancelled") }
            fail("cancellation must propagate")
        } catch (_: CancellationException) { }
        assertEquals("recovered", resolver.resolve { "recovered" })
    }

    @Test fun rejectsInvalidLimit() {
        assertThrows(IllegalArgumentException::class.java) { BoundedNameResolution(0) }
    }
}
