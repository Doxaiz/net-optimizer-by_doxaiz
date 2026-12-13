package com.doxaiz.netoptimizer.core.traffic

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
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
}
