package com.doxaiz.netoptimizer.core.dns

import com.doxaiz.netoptimizer.core.net.BoundedAbortRequests
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class CancellableDnsAttemptTest {
    private val loopback = InetAddress.getByName("127.0.0.1")

    @Test fun completedAttemptAcceptsValidResponse() = runBlocking {
        DatagramSocket(InetSocketAddress(loopback, 0)).use { server ->
            server.soTimeout = 5_000
            val failure = AtomicReference<Throwable?>()
            val responder = Thread {
                try {
                    val packet = DatagramPacket(ByteArray(512), 512)
                    server.receive(packet)
                    val query = packet.data.copyOf(packet.length)
                    val answer = query.copyOf().also {
                        it[2] = 0x81.toByte(); it[3] = 0x80.toByte(); it[7] = 1
                    } + byteArrayOf(0xc0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 1, 2, 3, 4)
                    server.send(DatagramPacket(answer, answer.size, packet.socketAddress))
                } catch (t: Throwable) { failure.set(t) }
            }.apply { isDaemon = true; start() }
            val result = CancellableDnsAttempt.measure(InetSocketAddress(loopback, server.localPort), bind = {})
            responder.join(5_000)
            assertFalse(responder.isAlive)
            failure.get()?.let { throw AssertionError("local responder failed", it) }
            assertTrue(result >= 0)
        }
    }

    @Test fun cancellingBlockedReceiveClosesSocketAndDoesNotPublishResult() = runBlocking {
        DatagramSocket(InetSocketAddress(loopback, 0)).use { server ->
            server.soTimeout = 5_000
            val client = AtomicReference<DatagramSocket>()
            var published = false
            val job = launch {
                CancellableDnsAttempt.measure(InetSocketAddress(loopback, server.localPort), 15_000,
                    createSocket = { DatagramSocket().also { client.set(it) } }, bind = {})
                published = true
            }
            withContext(Dispatchers.IO) { server.receive(DatagramPacket(ByteArray(512), 512)) }
            withTimeout(2_000) { job.cancelAndJoin() }
            withTimeout(2_000) { while (!client.get().isClosed) delay(10) }
            assertFalse(published)
        }
    }

    @Test fun cancelledWhileBindingDoesNotSendAfterBindingReturns() = runBlocking {
        DatagramSocket(InetSocketAddress(loopback, 0)).use { server ->
            server.soTimeout = 1_000
            val client = AtomicReference<DatagramSocket>()
            val entered = CountDownLatch(1)
            val release = CountDownLatch(1)
            val job = launch {
                CancellableDnsAttempt.measure(InetSocketAddress(loopback, server.localPort), 5_000,
                    createSocket = { DatagramSocket().also { client.set(it) } },
                    bind = { entered.countDown(); check(release.await(5, TimeUnit.SECONDS)) })
            }
            try {
                assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
                withTimeout(2_000) { job.cancelAndJoin() }
                withTimeout(2_000) { while (!client.get().isClosed) delay(10) }
            } finally { release.countDown() }
            val received = withContext(Dispatchers.IO) {
                try { server.receive(DatagramPacket(ByteArray(512), 512)); true }
                catch (_: SocketTimeoutException) { false }
            }
            assertFalse("a cancelled attempt sent a request after bind returned", received)
        }
    }

    @Test fun bindFailureDoesNotBecomeAResult() = runBlocking {
        val result = CancellableDnsAttempt.measure(InetSocketAddress(loopback, 53), bind = { throw SecurityException() })
        assertEquals(-1, result)
    }

    @Test fun cancelledBlockedBindRetainsCapacityUntilCleanup() = runBlocking {
        val runner = DnsAttemptRunner(1, BoundedAbortRequests(1))
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        var published = false
        val job = launch {
            runner.measure(InetSocketAddress(loopback, 53), bind = {
                entered.countDown(); check(release.await(10, TimeUnit.SECONDS))
            })
            published = true
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            repeat(100) {
                try { runner.measure(InetSocketAddress(loopback, 53), bind = {}); fail("capacity released early") }
                catch (_: DnsCapacityException) { }
            }
            assertFalse(published)
        } finally { release.countDown() }
        withTimeout(5_000) {
            while (true) {
                try {
                    assertEquals(-1, runner.measure(InetSocketAddress(loopback, 53), bind = { throw SecurityException() }))
                    break
                } catch (_: DnsCapacityException) { delay(10) }
            }
        }
    }

}
