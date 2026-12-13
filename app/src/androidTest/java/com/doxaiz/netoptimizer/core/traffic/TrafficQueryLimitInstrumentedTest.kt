package com.doxaiz.netoptimizer.core.traffic

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Simulated system-service stall, not a real NetworkStatsManager query. */
@RunWith(AndroidJUnit4::class)
class TrafficQueryLimitInstrumentedTest {
    @Test fun cancelledSystemQueryKeepsCapacityUntilItReturns() = runBlocking {
        val runner = BoundedTrafficQueries(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        var published = false
        val job = launch {
            runner.run(onFull = { "busy" }) {
                entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); "late"
            }
            published = true
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            repeat(100) { assertEquals("busy", runner.run(onFull = { "busy" }, work = { "unexpected" })) }
            assertFalse(published)
        } finally { release.countDown() }
        withTimeout(5_000) { while (!runner.run(onFull = { false }, work = { true })) delay(10) }
        assertFalse(published)
    }

    @Test fun stalledAppListIsBusyRatherThanEmpty() = runBlocking {
        val loader = ManualTargetsLoader(BoundedTrafficQueries(1), 1_000)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val pending = async {
            loader.load { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); emptyList() }
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            assertEquals(ManualTargetsResult.Busy, withTimeout(3_000) { pending.await() })
            repeat(100) { assertEquals(ManualTargetsResult.Busy, loader.load { emptyList() }) }
        } finally { release.countDown() }
        withTimeout(5_000) { while (loader.load { null } == ManualTargetsResult.Busy) delay(10) }
        assertEquals(ManualTargetsResult.Ready(emptyList()), loader.load { emptyList() })
    }


    @Test fun stalledProtectionCheckFailsClosed() = runBlocking {
        val checker = BoundedProtectionCheck(BoundedTrafficQueries(1), 1_000)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val pending = async { checker.allows { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); true } }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            assertFalse(withTimeout(3_000) { pending.await() })
            repeat(100) { assertFalse(checker.allows { true }) }
        } finally { release.countDown() }
        withTimeout(5_000) { while (!checker.allows { true }) delay(10) }
    }

}
