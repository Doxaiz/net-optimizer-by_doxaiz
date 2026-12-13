package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Loopback plus simulated blocked binder; no public network or modem needed. */
fun main() = runBlocking {
    val runner = KeepAlivePulseRunner(1, BoundedAbortRequests(1))
    DatagramSocket(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0)).use { server ->
        server.soTimeout = 5_000
        val result = runner.send(interruption = { null }, bind = {}, send = {
            val bytes = byteArrayOf(1, 2, 3)
            it.send(DatagramPacket(bytes, bytes.size, server.localSocketAddress))
        })
        check(result == KeepAliveStatus.SENT)
        withContext(Dispatchers.IO) { server.receive(DatagramPacket(ByteArray(8), 8)) }
        println("Loopback UDP: accepted by OS; no delivery beyond loopback claimed")
    }
    val entered = CountDownLatch(1)
    val release = CountDownLatch(1)
    val sends = AtomicInteger()
    var published = false
    val blocked = launch {
        runner.send(interruption = { null }, bind = {
            entered.countDown(); check(release.await(15, TimeUnit.SECONDS))
        }, send = { sends.incrementAndGet() })
        published = true
    }
    try {
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { blocked.cancelAndJoin() }
        repeat(1_000) {
            check(runner.send(interruption = { null }, bind = { error("must not bind") }, send = { error("must not send") }) == KeepAliveStatus.BUSY)
        }
        check(!published && sends.get() == 0)
        println("Cancelled blocked bind retains its slot across 1,000 starts; no late result")
    } finally { release.countDown() }
    withTimeout(5_000) {
        while (true) {
            val result = runner.send(interruption = { KeepAliveStatus.PAUSED_BATTERY }, bind = { error("must not bind") }, send = { error("must not send") })
            if (result != KeepAliveStatus.BUSY) { check(result == KeepAliveStatus.PAUSED_BATTERY); break }
            delay(10)
        }
    }
    check(sends.get() == 0)
    check(runner.send(interruption = { null }, bind = { throw SecurityException() }, send = { error("must not send") }) == KeepAliveStatus.SEND_FAILED)
    val checks = AtomicInteger()
    check(runner.send(interruption = { if (checks.incrementAndGet() == 1) null else KeepAliveStatus.PAUSED_NO_CELLULAR }, bind = {}, send = { error("network changed") }) == KeepAliveStatus.PAUSED_NO_CELLULAR)
    println("Capacity recovered; battery, bind failure and network change stop a new send")
    val afterSendChecks = AtomicInteger()
    check(runner.send(interruption = {
        if (afterSendChecks.incrementAndGet() < 3) null else KeepAliveStatus.PAUSED_BATTERY
    }, bind = {}, send = {}) == KeepAliveStatus.PAUSED_BATTERY)
    val blockedRunner = KeepAlivePulseRunner(1, BoundedAbortRequests(1))
    val blockingBind = CountDownLatch(1)
    val blockingClose = CountDownLatch(1)
    val allowBind = CountDownLatch(1)
    val allowClose = CountDownLatch(1)
    val socket = object : DatagramSocket() {
        override fun close() {
            blockingClose.countDown()
            check(allowClose.await(15, TimeUnit.SECONDS))
            super.close()
        }
    }
    val closeJob = launch {
        blockedRunner.send(createSocket = { socket }, interruption = { null }, bind = {
            blockingBind.countDown(); check(allowBind.await(15, TimeUnit.SECONDS))
        }, send = { error("cancelled") })
    }
    try {
        check(withContext(Dispatchers.IO) { blockingBind.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { closeJob.cancelAndJoin() }
        check(withContext(Dispatchers.IO) { blockingClose.await(5, TimeUnit.SECONDS) })
        repeat(1_000) {
            check(blockedRunner.send(interruption = { null }, bind = { error("bind") }, send = { error("send") }) == KeepAliveStatus.BUSY)
        }
    } finally { allowClose.countDown(); allowBind.countDown() }
    withTimeout(5_000) {
        while (true) {
            val status = blockedRunner.send(interruption = { KeepAliveStatus.PAUSED_BATTERY }, bind = { error("bind") }, send = { error("send") })
            if (status != KeepAliveStatus.BUSY) { check(status == KeepAliveStatus.PAUSED_BATTERY); break }
            delay(10)
        }
    }
    println("Blocked close does not block cancellation, and battery change after send is not reported as sent")
    val guardRunner = KeepAlivePulseRunner(1, BoundedAbortRequests(1))
    val guardEntered = CountDownLatch(1)
    val guardRelease = CountDownLatch(1)
    val binds = AtomicInteger()
    val guardJob = launch {
        guardRunner.send(interruption = {
            guardEntered.countDown(); check(guardRelease.await(15, TimeUnit.SECONDS)); null
        }, bind = { binds.incrementAndGet() }, send = { error("send after cancellation") })
    }
    try {
        check(withContext(Dispatchers.IO) { guardEntered.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { guardJob.cancelAndJoin() }
    } finally { guardRelease.countDown() }
    withTimeout(5_000) {
        while (true) {
            val status = guardRunner.send(interruption = { KeepAliveStatus.PAUSED_BATTERY }, bind = { error("bind") }, send = { error("send") })
            if (status != KeepAliveStatus.BUSY) break
            delay(10)
        }
    }
    check(binds.get() == 0)
    println("Cancellation during a blocked safety check starts no later socket bind")


    val loopRunner = KeepAlivePulseRunner(1, BoundedAbortRequests(1))
    val loopEntered = CountDownLatch(1)
    val loopRelease = CountDownLatch(1)
    val loopSends = AtomicInteger()
    val loop = KeepAliveLoop {
        loopRunner.send(interruption = { null }, bind = {
            if (loopEntered.count > 0) {
                loopEntered.countDown(); check(loopRelease.await(15, TimeUnit.SECONDS))
            }
        }, send = { loopSends.incrementAndGet() })
    }
    try {
        loop.start(this, 25)
        check(withContext(Dispatchers.IO) { loopEntered.await(5, TimeUnit.SECONDS) })
        loop.stop()
        check(loop.state.value == KeepAliveStatus.STOPPED)
        loop.start(this, 25)
        withTimeout(3_000) { loop.state.first { it == KeepAliveStatus.BUSY } }
        check(loopSends.get() == 0)
        loopRelease.countDown()
        withTimeout(5_000) { loop.state.first { it == KeepAliveStatus.SENT } }
        check(loopSends.get() >= 1)
        println("Stopping and restarting loop reports busy until old bind exits, then resumes")
    } finally { loopRelease.countDown(); loop.stop() }
}
