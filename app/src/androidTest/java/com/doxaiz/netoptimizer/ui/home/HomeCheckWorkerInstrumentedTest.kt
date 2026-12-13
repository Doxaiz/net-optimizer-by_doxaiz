package com.doxaiz.netoptimizer.ui.home

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.dns.DnsServer
import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.PingTarget
import com.doxaiz.netoptimizer.core.net.PingTestOutcome
import com.doxaiz.netoptimizer.core.net.PingTestRunner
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

/** Synthetic work only: no actual network or user data. */
@RunWith(AndroidJUnit4::class)
class HomeCheckWorkerInstrumentedTest {
    @Test fun blockedNetworkCheckIsOffMainAndCannotStartPingAfterTimeout() = runBlocking {
        val runner = PingTestRunner(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val cleanup = CountDownLatch(1)
        val onMain = AtomicInteger()
        val pingCalls = AtomicInteger()
        val target = PingTarget("Test", "example.com", 443, "")
        val ping = PingResult(target, 30, 2, 0, true, 6, 6, PingStatus.COMPLETED)
        try {
            val task = async { runner.run(2_000) {
                try {
                    if (Looper.getMainLooper().thread === Thread.currentThread()) onMain.incrementAndGet()
                    HomeCheckPlan.run(
                        sameNetwork = { entered.countDown(); check(release.await(20, TimeUnit.SECONDS)); true },
                        includeDns = true,
                        ping = { pingCalls.incrementAndGet(); ping },
                        dns = { listOf(DnsServer("Test", "1.1.1.1", "", 10, 5)) })
                } finally { cleanup.countDown() }
            } }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            assertEquals(PingTestOutcome.TimedOut, task.await())
            assertEquals(PingTestOutcome.Busy, runner.run(500) { 2 })
        } finally { release.countDown() }
        assertTrue(withContext(Dispatchers.IO) { cleanup.await(10, TimeUnit.SECONDS) })
        withTimeout(10_000) { while (runner.run(2_000) { 3 } != PingTestOutcome.Value(3)) delay(10) }
        assertEquals(0, onMain.get())
        assertEquals(0, pingCalls.get())
    }
}
