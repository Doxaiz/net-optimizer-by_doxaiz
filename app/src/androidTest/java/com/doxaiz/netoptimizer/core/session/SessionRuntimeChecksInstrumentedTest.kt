package com.doxaiz.netoptimizer.core.session

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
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

/** Simulated reads, no cellular traffic or real settings are touched. */
@RunWith(AndroidJUnit4::class)
class SessionRuntimeChecksInstrumentedTest {
    @Test fun blockedNetworkReadTimesOutWithoutPublishingLateResult() = runBlocking {
        val checks = SessionRuntimeChecks(1, 2_000)
        val guard = SessionNetworkGuard("mobile")
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val exited = CountDownLatch(1)
        val mainReads = AtomicInteger()
        try {
            val result = async {
                checks.sameNetwork(guard) {
                    try {
                        if (Looper.getMainLooper().thread === Thread.currentThread()) mainReads.incrementAndGet()
                        entered.countDown(); check(release.await(20, TimeUnit.SECONDS)); "mobile"
                    } finally { exited.countDown() }
                }
            }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            assertFalse(result.await())
            assertNull(checks.batteryOk { error("occupied slot") })
            guard.lost("mobile")
        } finally { release.countDown() }
        assertTrue(withContext(Dispatchers.IO) { exited.await(10, TimeUnit.SECONDS) })
        withTimeout(10_000) { while (checks.batteryOk { true } != true) delay(10) }
        assertFalse(checks.sameNetwork(guard) { "mobile" })
        assertEquals(0, mainReads.get())
    }
}
