package com.doxaiz.netoptimizer.core.net

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.session.SessionProbeAction
import com.doxaiz.netoptimizer.core.session.SessionProbePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Synthetic calls only: no cellular traffic or real endpoints. */
@RunWith(AndroidJUnit4::class)
class PingTestRunnerInstrumentedTest {
    @Test fun timeoutKeepsSlotsAndDiscardsLateResults() = runBlocking {
        val runner = PingTestRunner(2)
        val entered = CountDownLatch(2)
        val release = CountDownLatch(1)
        val cleaning = CountDownLatch(2)
        val finish = CountDownLatch(1)
        val attempts = AtomicInteger()
        try {
            val tasks = List(2) { async { runner.run(2_000) {
                try { entered.countDown(); check(release.await(20, TimeUnit.SECONDS)); 99 }
                finally { cleaning.countDown(); check(finish.await(20, TimeUnit.SECONDS)) }
            } } }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            tasks.forEach { assertEquals(PingTestOutcome.TimedOut, it.await()) }
            repeat(50) { assertEquals(PingTestOutcome.Busy, runner.run(500) { attempts.incrementAndGet() }) }
            release.countDown()
            assertTrue(withContext(Dispatchers.IO) { cleaning.await(10, TimeUnit.SECONDS) })
            assertEquals(PingTestOutcome.Busy, runner.run(500) { attempts.incrementAndGet() })
            assertEquals(0, attempts.get())
        } finally { release.countDown(); finish.countDown() }
        withTimeout(10_000) { while (runner.run(2_000) { 3 } != PingTestOutcome.Value(3)) delay(10) }
    }

    @Test fun timedOutSeriesIsNotAConnectionFailureMeasurement() = runBlocking {
        val target = PingTarget("Test", "example.com", 443, "")
        val result = PingMeasurementPlan.result(target, emptyList(), PingStatus.TIMED_OUT)
        assertEquals(-1, result.avgMs)
        assertEquals(-1, result.lossPercent)
        assertEquals(0, result.attemptsMade)
        assertEquals(PingResultValidity.INVALID, result.validity())
        assertEquals(SessionProbeAction.PAUSE_TIMEOUT, SessionProbePolicy.run { result }.action)
    }
    @Test fun cancelledBlockedNetworkCheckCannotStartDnsOrPublishProgress() = runBlocking {
        val runner = PingTestRunner(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val cleanup = CountDownLatch(1)
        val resolve = AtomicInteger()
        val progress = AtomicInteger()
        val target = PingTarget("Test", "example.com", 443, "")
        try {
            val task = async {
                runner.run(2_000) {
                    try {
                        PingMeasurementPlan.run(target, 6,
                            sameNetwork = { entered.countDown(); check(release.await(20, TimeUnit.SECONDS)); true },
                            batteryOk = { true }, resolve = { resolve.incrementAndGet(); "address" },
                            connect = { 10 }, onProgress = { _, _ -> progress.incrementAndGet() })
                    } finally { cleanup.countDown() }
                }
            }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            assertEquals(PingTestOutcome.TimedOut, task.await())
        } finally { release.countDown() }
        assertTrue(withContext(Dispatchers.IO) { cleanup.await(10, TimeUnit.SECONDS) })
        assertEquals(0, resolve.get())
        assertEquals(0, progress.get())
    }

}
