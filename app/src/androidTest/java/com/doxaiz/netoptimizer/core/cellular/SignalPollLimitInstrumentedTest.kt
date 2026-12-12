package com.doxaiz.netoptimizer.core.cellular

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Synthetic blocked call; no Android telephony API is invoked. */
@RunWith(AndroidJUnit4::class)
class SignalPollLimitInstrumentedTest {
    @Test fun cancelledPollRetainsSlotUntilBlockingCallReturns() = runBlocking {
        val polls = BoundedSignalPolls(1, 10)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val started = AtomicInteger()
        val old = launch(Dispatchers.IO) {
            polls.run { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)) }
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            old.cancel()
            val waiting = launch(Dispatchers.IO) { polls.run { started.incrementAndGet() } }
            delay(100)
            assertEquals(0, started.get())
            withTimeout(2_000) { waiting.cancelAndJoin() }
        } finally { release.countDown() }
        withTimeout(5_000) { old.join() }
        assertEquals("fresh", withTimeout(5_000) { polls.run { "fresh" } })
    }
}
