package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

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

/** Loopback and a simulated blocked connect; never probes a public network. */
fun main() = runBlocking {
    val local = InetAddress.getByName("127.0.0.1")
    ServerSocket(0, 1, local).use { server ->
        val result = CancellableTcpAttempt.measure(InetSocketAddress(local, server.localPort), bind = {})
        check(result >= 0)
        server.soTimeout = 2_000
        withContext(Dispatchers.IO) { server.accept().close() }
        println("Completed TCP connection to loopback accepted")
    }
    val fake = BlockingSocket()
    var published = false
    val blocked = launch {
        CancellableTcpAttempt.measure(InetSocketAddress(local, 80), createSocket = { fake }, bind = {})
        published = true
    }
    try {
        check(withContext(Dispatchers.IO) { fake.entered.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { blocked.cancelAndJoin() }
        check(withContext(Dispatchers.IO) { fake.closed.await(5, TimeUnit.SECONDS) })
        check(!published)
        println("Simulated blocked connect: socket closed, no result published")
    } finally { fake.release.countDown() }
    val waiting = BlockingSocket()
    val bindEntered = CountDownLatch(1)
    val bindRelease = CountDownLatch(1)
    val binding = launch {
        CancellableTcpAttempt.measure(InetSocketAddress(local, 80), createSocket = { waiting }, bind = {
            bindEntered.countDown(); check(bindRelease.await(5, TimeUnit.SECONDS))
        })
    }
    try {
        check(withContext(Dispatchers.IO) { bindEntered.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { binding.cancelAndJoin() }
        check(withContext(Dispatchers.IO) { waiting.closed.await(5, TimeUnit.SECONDS) })
    } finally { bindRelease.countDown() }
    check(!withContext(Dispatchers.IO) { waiting.entered.await(300, TimeUnit.MILLISECONDS) })
    check(CancellableTcpAttempt.measure(InetSocketAddress(local, 80), bind = { throw SecurityException() }) == -1)
    // Two uncooperative vendor calls retain capacity after their callers cancel.
    val runner = TcpAttemptRunner(2, BoundedAbortRequests(2))
    val stuck = List(2) { BlockingSocket() }
    val jobs = stuck.map { fakeSocket -> launch {
        runner.measure(InetSocketAddress(local, 80), createSocket = { fakeSocket }, bind = {})
    } }
    try {
        for (fakeSocket in stuck) check(withContext(Dispatchers.IO) { fakeSocket.entered.await(5, TimeUnit.SECONDS) })
        jobs.forEach { withTimeout(2_000) { it.cancelAndJoin() } }
        repeat(1_000) {
            try {
                runner.measure(InetSocketAddress(local, 80), bind = {})
                error("blocked workers must retain capacity")
            } catch (_: TcpCapacityException) { }
        }
        println("Two cancelled blocked TCP attempts hold capacity across 1,000 new attempts")
    } finally { stuck.forEach { it.release.countDown() } }
    // Capacity is released only after the worker and its socket cleanup actually finish.
    withTimeout(5_000) {
        while (true) {
            try {
                val result = runner.measure(InetSocketAddress(local, 80), createSocket = {
                    object : Socket() { override fun connect(endpoint: SocketAddress?, timeout: Int) {} }
                }, bind = {})
                check(result >= 0)
                break
            } catch (_: TcpCapacityException) { delay(10) }
        }
    }
    println("TCP capacity recovers after blocked calls and cleanup finish")
    val attempts = AtomicInteger()
    val progress = AtomicInteger()
    try {
        TcpProbeSequence.run(3, { true }, { attempts.incrementAndGet(); throw CancellationException() }) { _, _ -> progress.incrementAndGet() }
        error("cancellation swallowed")
    } catch (_: CancellationException) { }
    check(attempts.get() == 1 && progress.get() == 0)
    println("Cancelled bind starts no connect; cancelled series publishes no extra progress")
}
