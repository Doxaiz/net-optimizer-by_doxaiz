package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Simulated role lookup; never changes settings or contacts Android services. */
fun main() = runBlocking {
    val checker = BoundedProtectionCheck(BoundedTrafficQueries(1), 1_000)
    check(checker.allows { true })
    check(!checker.allows { false })
    check(!checker.allows { throw SecurityException("unavailable") })
    val entered = CountDownLatch(1)
    val release = CountDownLatch(1)
    val lateCompleted = AtomicBoolean(false)
    val pending = async {
        checker.allows { entered.countDown(); check(release.await(15, TimeUnit.SECONDS)); lateCompleted.set(true); true }
    }
    try {
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        check(!withTimeout(3_000) { pending.await() })
        repeat(1_000) { check(!checker.allows { error("lookup started while busy") }) }
        val sends = AtomicInteger()
        BatchStop.run(listOf(StopTarget(10001, "example.app", "Example")),
            eligible = { checker.allows { error("must stay busy") } },
            send = { sends.incrementAndGet(); true }, onResult = { check(it.outcome == StopOutcome.PROTECTED_OR_CHANGED) })
        check(sends.get() == 0 && !lateCompleted.get())
        println("Timed-out and 1,000 busy checks fail closed; no stop command is sent")
    } finally { release.countDown() }
    withTimeout(5_000) { while (!checker.allows { true }) delay(10) }
    val entered2 = CountDownLatch(1)
    val release2 = CountDownLatch(1)
    val published = AtomicBoolean(false)
    val cancelled = launch {
        checker.allows { entered2.countDown(); check(release2.await(10, TimeUnit.SECONDS)); true }
        published.set(true)
    }
    try {
        check(withContext(Dispatchers.IO) { entered2.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { cancelled.cancelAndJoin() }
        check(!published.get() && !checker.allows { error("must stay busy") })
    } finally { release2.countDown() }
    withTimeout(5_000) { while (!checker.allows { true }) delay(10) }
    check(!published.get())
    println("Caller cancellation suppresses late permission; capacity recovers")
}
