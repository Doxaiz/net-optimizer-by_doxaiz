package com.doxaiz.netoptimizer.core.net

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() {
    val requests = BoundedAbortRequests(2)
    val started = CountDownLatch(2)
    val release = CountDownLatch(1)
    val completed = CountDownLatch(2)
    val unexpected = AtomicInteger()
    try {
        repeat(2) {
            check(requests.schedule {
                try { started.countDown(); check(release.await(10, TimeUnit.SECONDS)) }
                finally { completed.countDown() }
            })
        }
        check(started.await(5, TimeUnit.SECONDS))
        repeat(1_000) { check(!requests.schedule { unexpected.incrementAndGet() }) }
        check(unexpected.get() == 0)
    } finally { release.countDown() }
    check(completed.await(5, TimeUnit.SECONDS))
    val recovered = CountDownLatch(1)
    val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
    while (!requests.schedule { recovered.countDown() }) {
        check(System.nanoTime() < deadline)
        Thread.yield()
    }
    check(recovered.await(5, TimeUnit.SECONDS))
    val failing = BoundedAbortRequests(1)
    val attempted = CountDownLatch(1)
    check(failing.schedule { attempted.countDown(); error("simulated failure") })
    check(attempted.await(5, TimeUnit.SECONDS))
    val afterFailure = CountDownLatch(1)
    val failureDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
    while (!failing.schedule { afterFailure.countDown() }) {
        check(System.nanoTime() < failureDeadline)
        Thread.yield()
    }
    check(afterFailure.await(5, TimeUnit.SECONDS))
    println("Two stuck abort calls limit 1,000 extra requests; capacity recovers after completion or error")
}
