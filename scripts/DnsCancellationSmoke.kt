package com.doxaiz.netoptimizer.core.dns

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Real loopback UDP sockets; the Android network binder is deliberately simulated. */
fun main() = runBlocking {
    val local = InetAddress.getByName("127.0.0.1")
    DatagramSocket(InetSocketAddress(local, 0)).use { server ->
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
        val result = CancellableDnsAttempt.measure(InetSocketAddress(local, server.localPort), bind = {})
        responder.join(5_000)
        check(!responder.isAlive)
        failure.get()?.let { throw AssertionError("local responder failed", it) }
        check(result >= 0)
        println("Completed UDP attempt: matching response accepted")
    }
    DatagramSocket(InetSocketAddress(local, 0)).use { server ->
        server.soTimeout = 5_000
        val client = AtomicReference<DatagramSocket>()
        var published = false
        val job = launch {
            CancellableDnsAttempt.measure(InetSocketAddress(local, server.localPort), 15_000,
                createSocket = { DatagramSocket().also { client.set(it) } }, bind = {})
            published = true
        }
        withContext(Dispatchers.IO) { server.receive(DatagramPacket(ByteArray(512), 512)) }
        withTimeout(2_000) { job.cancelAndJoin() }
        check(client.get().isClosed && !published)
        println("Cancelled during blocked UDP receive: socket closed, no result published")
    }
    DatagramSocket(InetSocketAddress(local, 0)).use { server ->
        server.soTimeout = 1_000
        val client = AtomicReference<DatagramSocket>()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val job = launch {
            CancellableDnsAttempt.measure(InetSocketAddress(local, server.localPort), 5_000,
                createSocket = { DatagramSocket().also { client.set(it) } },
                bind = { entered.countDown(); check(release.await(5, TimeUnit.SECONDS)) })
        }
        try {
            check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
            withTimeout(2_000) { job.cancelAndJoin() }
            check(client.get().isClosed)
        } finally { release.countDown() }
        val received = withContext(Dispatchers.IO) {
            try { server.receive(DatagramPacket(ByteArray(512), 512)); true }
            catch (_: SocketTimeoutException) { false }
        }
        check(!received)
        println("Cancelled during simulated network bind: no later request sent")
    }
    check(CancellableDnsAttempt.measure(InetSocketAddress(local, 53), bind = { throw SecurityException() }) == -1)
    println("Bind errors fail closed; no public network used")
}
