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
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Simulated vendor block; no public traffic or modem required. */
@RunWith(AndroidJUnit4::class)
class KeepAlivePulseInstrumentedTest {
    @Test fun cancelledBlockedBindRemainsBounded() = runBlocking {
        val runner = KeepAlivePulseRunner(1, BoundedAbortRequests(1))
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val sends = AtomicInteger()
        var published = false
        val job = launch {
            runner.send(interruption = { null }, bind = {
                entered.countDown(); check(release.await(10, TimeUnit.SECONDS))
            }, send = { sends.incrementAndGet() })
            published = true
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            repeat(100) {
                assertEquals(KeepAliveStatus.BUSY, runner.send(interruption = { null }, bind = { fail("bind") }, send = { fail("send") }))
            }
            assertFalse(published)
        } finally { release.countDown() }
        withTimeout(5_000) {
            while (true) {
                val status = runner.send(interruption = { KeepAliveStatus.PAUSED_BATTERY }, bind = { fail("bind") }, send = { fail("send") })
                if (status != KeepAliveStatus.BUSY) { assertEquals(KeepAliveStatus.PAUSED_BATTERY, status); break }
                delay(10)
            }
        }
        assertEquals(0, sends.get())
    }

    @Test fun cancelledSafetyCheckDoesNotStartSocketBind() = runBlocking {
        val runner = KeepAlivePulseRunner(1, BoundedAbortRequests(1))
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val binds = AtomicInteger()
        val job = launch {
            runner.send(interruption = {
                entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); null
            }, bind = { binds.incrementAndGet() }, send = { fail("send after cancellation") })
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
        } finally { release.countDown() }
        withTimeout(5_000) {
            while (true) {
                val status = runner.send(interruption = { KeepAliveStatus.PAUSED_BATTERY }, bind = { fail("bind") }, send = { fail("send") })
                if (status != KeepAliveStatus.BUSY) break
                delay(10)
            }
        }
        assertEquals(0, binds.get())
    }

}
