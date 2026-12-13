package com.doxaiz.netoptimizer.core.dns

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.net.BoundedAbortRequests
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
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Simulates blocked vendor calls on the emulator; no public network or modem is used. */
@RunWith(AndroidJUnit4::class)
class DnsCapacityInstrumentedTest {
    @Test fun cancellationDoesNotWaitForCloseAndCapacityIsRetained() = runBlocking {
        val runner = DnsAttemptRunner(1, BoundedAbortRequests(1))
        val bindEntered = CountDownLatch(1)
        val closeEntered = CountDownLatch(1)
        val releaseBind = CountDownLatch(1)
        val releaseClose = CountDownLatch(1)
        val socket = object : DatagramSocket() {
            override fun close() {
                closeEntered.countDown()
                check(releaseClose.await(10, TimeUnit.SECONDS))
                super.close()
            }
        }
        val address = InetSocketAddress("127.0.0.1", 53)
        var published = false
        val job = launch {
            runner.measure(address, createSocket = { socket }, bind = {
                bindEntered.countDown()
                check(releaseBind.await(10, TimeUnit.SECONDS))
            })
            published = true
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { bindEntered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            assertTrue(withContext(Dispatchers.IO) { closeEntered.await(5, TimeUnit.SECONDS) })
            assertFalse(published)
            repeat(100) {
                try { runner.measure(address, bind = {}); fail("capacity released before bind returned") }
                catch (_: DnsCapacityException) { }
            }
        } finally {
            releaseClose.countDown()
            releaseBind.countDown()
        }
        withTimeout(5_000) {
            while (true) {
                try {
                    assertEquals(-1, runner.measure(address, bind = { throw SecurityException() }))
                    break
                } catch (_: DnsCapacityException) { delay(10) }
            }
        }
    }
}
