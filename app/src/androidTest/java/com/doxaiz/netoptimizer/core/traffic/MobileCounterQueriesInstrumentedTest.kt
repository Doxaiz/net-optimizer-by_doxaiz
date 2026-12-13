package com.doxaiz.netoptimizer.core.traffic

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class MobileCounterQueriesInstrumentedTest {
    @Test fun blockedReadsRemainBoundedAndRecoveryDoesNotPublishLateValues() = runBlocking {
        val queries = MobileCounterQueries(2, 2_000)
        val started = CountDownLatch(2)
        val release = CountDownLatch(1)
        val cleaning = CountDownLatch(2)
        val cleanupRelease = CountDownLatch(1)
        val late = AtomicInteger()
        try {
            val tasks = List(2) { async {
                queries.read {
                    try {
                        started.countDown(); check(release.await(20, TimeUnit.SECONDS))
                        currentCoroutineContext().ensureActive(); late.incrementAndGet(); 10
                    } finally { cleaning.countDown(); check(cleanupRelease.await(20, TimeUnit.SECONDS)) }
                }
            } }
            assertTrue(withContext(Dispatchers.IO) { started.await(10, TimeUnit.SECONDS) })
            tasks.forEach { assertEquals(MobileCounterQueryResult.TimedOut, it.await()) }
            repeat(50) { assertEquals(MobileCounterQueryResult.Busy, queries.read { fail("unexpected read"); 0 }) }
            release.countDown()
            assertTrue(withContext(Dispatchers.IO) { cleaning.await(10, TimeUnit.SECONDS) })
            assertEquals(MobileCounterQueryResult.Busy, queries.read { fail("cleanup not finished"); 0 })
            assertEquals(0, late.get())
        } finally { release.countDown(); cleanupRelease.countDown() }
        withTimeout(10_000) { while (queries.read { 3 } != MobileCounterQueryResult.Value(3)) delay(10) }
        assertEquals(0, late.get())
    }
    @Test fun lateUncooperativeValueIsNeverDeliveredAfterTimeout() = runBlocking {
        val queries = MobileCounterQueries(1, 2_000)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val returned = CountDownLatch(1)
        val published = AtomicInteger()
        try {
            val task = async {
                val result = queries.read {
                    entered.countDown(); check(release.await(20, TimeUnit.SECONDS)); returned.countDown()
                    999 // Simulated system call does not cooperate with cancellation.
                }
                if (result is MobileCounterQueryResult.Value) published.incrementAndGet()
                result
            }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            assertEquals(MobileCounterQueryResult.TimedOut, task.await())
            assertEquals(MobileCounterQueryResult.Busy, queries.read { fail("must remain busy"); 0 })
        } finally { release.countDown() }
        assertTrue(withContext(Dispatchers.IO) { returned.await(10, TimeUnit.SECONDS) })
        withTimeout(10_000) { while (queries.read { 1 } != MobileCounterQueryResult.Value(1)) delay(10) }
        assertEquals(0, published.get())
    }

    @Test fun probeMapsUnexpectedFailureAndDropsCancelledResult() = runBlocking {
        assertEquals(MobileLoadResult.Failure(MobileLoadFailure.COUNTERS_UNAVAILABLE),
            MobileLoadProbePolicy.run { throw IllegalStateException("vendor error") })
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val published = AtomicInteger()
        val task = launch {
            MobileLoadProbePolicy.run {
                withContext(NonCancellable) { entered.complete(Unit); release.await() }
                MobileLoadResult.Failure(MobileLoadFailure.NO_MOBILE)
            }
            published.incrementAndGet()
        }
        entered.await()
        task.cancel(CancellationException("cancel")); release.complete(Unit)
        withTimeout(5_000) { task.join() }
        assertEquals(0, published.get())
    }

}
