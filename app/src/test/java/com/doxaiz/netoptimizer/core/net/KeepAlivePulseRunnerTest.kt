package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class KeepAlivePulseRunnerTest {
    @Test fun cancelledStuckBindDoesNotStartAnotherSendAndRetainsSlot() = runBlocking {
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

    @Test fun networkChangeAfterBindPreventsSend() = runBlocking {
        val runner = KeepAlivePulseRunner(1, BoundedAbortRequests(1))
        val checks = AtomicInteger()
        val status = runner.send(
            interruption = { if (checks.incrementAndGet() == 1) null else KeepAliveStatus.PAUSED_NO_CELLULAR },
            bind = {}, send = { fail("must not send") }
        )
        assertEquals(KeepAliveStatus.PAUSED_NO_CELLULAR, status)
    }

    @Test fun postSendBatteryChangeIsNotReportedAsSuccessful() = runBlocking {
        val runner = KeepAlivePulseRunner(1, BoundedAbortRequests(1))
        val checks = AtomicInteger()
        val sends = AtomicInteger()
        val status = runner.send(
            interruption = { if (checks.incrementAndGet() < 3) null else KeepAliveStatus.PAUSED_BATTERY },
            bind = {}, send = { sends.incrementAndGet() }
        )
        assertEquals(1, sends.get())
        assertEquals(KeepAliveStatus.PAUSED_BATTERY, status)
    }


    @Test fun cancellationDuringSafetyCheckNeverStartsBind() = runBlocking {
        val runner = KeepAlivePulseRunner(1, BoundedAbortRequests(1))
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val bound = AtomicInteger()
        val job = launch {
            runner.send(interruption = {
                entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); null
            }, bind = { bound.incrementAndGet() }, send = { fail("send after cancellation") })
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
        assertEquals(0, bound.get())
    }

}
