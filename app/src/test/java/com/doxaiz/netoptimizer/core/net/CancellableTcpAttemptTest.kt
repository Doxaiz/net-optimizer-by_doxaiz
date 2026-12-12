package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class CancellableTcpAttemptTest {
    private val loopback = InetAddress.getByName("127.0.0.1")

    private class BlockingSocket : Socket() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val closed = CountDownLatch(1)
        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            entered.countDown()
            check(release.await(5, TimeUnit.SECONDS))
            if (isClosed) throw SocketException("closed")
        }
        override fun close() { try { super.close() } finally { closed.countDown() } }
    }

    @Test fun completesRealLoopbackConnection() = runBlocking {
        ServerSocket(0, 1, loopback).use { server ->
            val result = CancellableTcpAttempt.measure(InetSocketAddress(loopback, server.localPort), bind = {})
            assertTrue(result >= 0)
            server.soTimeout = 2_000
            withContext(Dispatchers.IO) { server.accept().close() }
        }
    }

    @Test fun cancellationDuringConnectClosesSocketAndDoesNotPublish() = runBlocking {
        val fake = BlockingSocket()
        var published = false
        val job = launch {
            CancellableTcpAttempt.measure(InetSocketAddress(loopback, 80), createSocket = { fake }, bind = {})
            published = true
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { fake.entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            assertTrue(withContext(Dispatchers.IO) { fake.closed.await(5, TimeUnit.SECONDS) })
            assertFalse(published)
        } finally { fake.release.countDown() }
    }

    @Test fun cancellationDuringBindDoesNotStartConnect() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val socket = AtomicReference<BlockingSocket>()
        val binds = AtomicInteger()
        val job = launch {
            CancellableTcpAttempt.measure(InetSocketAddress(loopback, 80),
                createSocket = { BlockingSocket().also { socket.set(it) } },
                bind = { binds.incrementAndGet(); entered.countDown(); check(release.await(5, TimeUnit.SECONDS)) })
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            assertTrue(withContext(Dispatchers.IO) { socket.get().closed.await(5, TimeUnit.SECONDS) })
        } finally { release.countDown() }
        assertEquals(1, binds.get())
        assertFalse(withContext(Dispatchers.IO) { socket.get().entered.await(300, TimeUnit.MILLISECONDS) })
    }

    @Test fun bindFailureIsNotAValidLatency() = runBlocking {
        assertEquals(-1, CancellableTcpAttempt.measure(InetSocketAddress(loopback, 80), bind = { throw SecurityException() }))
    }
}
