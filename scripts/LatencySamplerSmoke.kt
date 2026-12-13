package com.doxaiz.netoptimizer.core.net

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** No public network: simulated vendor connect keeps a sampler blocked beyond finish(). */
fun main() {
    val slots = LatencySamplerSlots(1)
    val entered = CountDownLatch(1)
    val release = CountDownLatch(1)
    val calls = AtomicInteger()
    val probe = DownloadLatencyProbe(AtomicBoolean(false), {}, {
        if (calls.incrementAndGet() <= 4) 20 else {
            entered.countDown()
            check(release.await(15, TimeUnit.SECONDS))
            60
        }
    }, sampleIntervalMs = 0, samplerSlots = slots)
    try {
        probe.measureIdle()
        probe.onBytes(100)
        check(entered.await(5, TimeUnit.SECONDS))
        probe.onBytes(100)
        val result = probe.finish()
        check(probe.samplerRunning() && result.loadedSuccesses == 0 && result.differenceMs == null)
        repeat(1_000) {
            val newCalls = AtomicInteger()
            val other = DownloadLatencyProbe(AtomicBoolean(false), {}, { newCalls.incrementAndGet(); 20 }, 0, slots)
            other.measureIdle()
            other.onBytes(1)
            check(!other.samplerRunning() && newCalls.get() == 4)
            check(other.finish().differenceMs == null)
        }
        println("A blocked latency sampler occupies its slot across 1,000 later speed tests; no partial result published")
    } finally { release.countDown() }
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
    while (probe.samplerRunning() && System.nanoTime() < deadline) Thread.sleep(10)
    check(!probe.samplerRunning())
    val done = CountDownLatch(1)
    val recovered = slots.start { done.countDown() }
    check(recovered != null && done.await(5, TimeUnit.SECONDS))
    recovered.join(5_000)
    println("Sampler capacity recovers only after the blocked worker really returns")
    val twoSlots = LatencySamplerSlots(2)
    val bothEntered = CountDownLatch(2)
    val bothRelease = CountDownLatch(1)
    val both = (1..2).map {
        checkNotNull(twoSlots.start { bothEntered.countDown(); check(bothRelease.await(10, TimeUnit.SECONDS)) })
    }
    try {
        check(bothEntered.await(5, TimeUnit.SECONDS))
        repeat(1_000) { check(twoSlots.start { error("unexpected sampler") } == null) }
    } finally { bothRelease.countDown() }
    both.forEach { it.join(5_000); check(!it.isAlive) }
    val returned = checkNotNull(twoSlots.start {})
    returned.join(5_000)
    println("Production-sized limit of two rejects 1,000 extra threads and recovers")
}
