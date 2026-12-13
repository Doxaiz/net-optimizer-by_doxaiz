package com.doxaiz.netoptimizer.core.cellular

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

fun main() {
    val slots = CellRefreshSlots(2)
    val gate = CellRefreshGate<String>()
    gate.start()
    val firstLease = checkNotNull(slots.tryAcquire())
    val first = checkNotNull(gate.tryStart(0))
    gate.stop(); gate.start()
    val secondLease = checkNotNull(slots.tryAcquire())
    val second = checkNotNull(gate.tryStart(45_000))
    repeat(10_000) { check(slots.tryAcquire() == null) }
    gate.complete(first, "late", 45_000)
    firstLease.release()
    check(gate.take() == null)
    val thirdLease = checkNotNull(slots.tryAcquire())
    val pool = Executors.newFixedThreadPool(8)
    val start = CountDownLatch(1)
    try {
        val tasks = (0 until 200).map { pool.submit { start.await(); firstLease.release() } }
        start.countDown()
        tasks.forEach { it.get(5, TimeUnit.SECONDS) }
        check(slots.tryAcquire() == null)
    } finally { pool.shutdownNow() }
    gate.complete(second, "fresh", 45_000)
    secondLease.release()
    check(gate.take() == "fresh")
    thirdLease.release()
    check(slots.tryAcquire() != null && slots.tryAcquire() != null && slots.tryAcquire() == null)
    val deadlineGate = CellRefreshGate<String>()
    deadlineGate.start()
    val timedOut = checkNotNull(deadlineGate.tryStart(1_000))
    deadlineGate.complete(timedOut, "too late", 46_000)
    check(deadlineGate.take() == null)
    val valid = checkNotNull(deadlineGate.tryStart(46_000))
    deadlineGate.complete(valid, "on time", 90_999)
    check(deadlineGate.take() == "on time")
    println("Callbacks at or beyond the deadline are discarded even if no retry was started")
    println("Two unresolved cell refreshes block 10,000 retries; late and duplicate callbacks recover exactly one slot")
    println("Synthetic callback model only: modem and Android service were not exercised")
}
