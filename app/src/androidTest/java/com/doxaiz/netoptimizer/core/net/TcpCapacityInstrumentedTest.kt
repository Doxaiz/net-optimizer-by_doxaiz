package com.doxaiz.netoptimizer.core.net

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Simulated vendor block; no external network or modem is used. */
@RunWith(AndroidJUnit4::class)
class TcpCapacityInstrumentedTest {
    @Test fun cancelledAttemptHoldsCapacityUntilVendorCallActuallyReturns() = runBlocking {
        val runner = TcpAttemptRunner(1, BoundedAbortRequests(1))
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val fake = object : Socket() {
            override fun connect(endpoint: SocketAddress?, timeout: Int) {
                entered.countDown()
                check(release.await(10, TimeUnit.SECONDS))
            }
        }
        val address = InetSocketAddress("127.0.0.1", 12345)
        val job = launch { runner.measure(address, createSocket = { fake }, bind = {}) }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            repeat(100) {
                try { runner.measure(address, bind = {}); fail("capacity was released too early") }
                catch (_: TcpCapacityException) { }
            }
        } finally { release.countDown() }
        withTimeout(5_000) {
            while (true) {
                try {
                    runner.measure(address, createSocket = {
                        object : Socket() { override fun connect(endpoint: SocketAddress?, timeout: Int) {} }
                    }, bind = {})
                    break
                } catch (_: TcpCapacityException) { delay(10) }
            }
        }
    }
}
