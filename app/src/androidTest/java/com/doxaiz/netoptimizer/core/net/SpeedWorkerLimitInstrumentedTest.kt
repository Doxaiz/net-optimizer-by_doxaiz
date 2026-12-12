package com.doxaiz.netoptimizer.core.net

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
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

/** Simulated blocked call; no mobile connection or Cloudflare traffic is used. */
@RunWith(AndroidJUnit4::class)
class SpeedWorkerLimitInstrumentedTest {
    @Test fun cancelledWorkerOccupiesSlotUntilItActuallyFinishes() = runBlocking {
        val workers = BoundedSpeedWorkers(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val job = launch {
            workers.run(onFull = { "busy" }, onCancel = {}) {
                entered.countDown()
                check(release.await(10, TimeUnit.SECONDS))
                "late"
            }
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            assertEquals("busy", workers.run(onFull = { "busy" }, onCancel = {}) { "wrong" })
        } finally {
            release.countDown()
        }
        val result = withTimeout(5_000) {
            var value: String
            do {
                value = workers.run(onFull = { "busy" }, onCancel = {}) { "ok" }
                if (value == "busy") delay(10)
            } while (value == "busy")
            value
        }
        assertEquals("ok", result)
    }
    @Test fun blockedAbortCannotCreateUnlimitedAdditionalRequests() {
        val requests = BoundedAbortRequests(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            assertTrue(requests.schedule { entered.countDown(); check(release.await(8, TimeUnit.SECONDS)) })
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            repeat(100) { assertFalse(requests.schedule { error("Unexpected abort") }) }
        } finally {
            release.countDown()
        }
    }
}
