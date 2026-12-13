package com.doxaiz.netoptimizer.core.session

import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    val limiter = SessionExportLimiter(100)
    val entered = CountDownLatch(1)
    val release = CountDownLatch(1)
    val cleaning = CountDownLatch(1)
    val finishCleanup = CountDownLatch(1)
    val publishes = AtomicInteger()
    try {
        val timed = async {
            limiter.export {
                try {
                    entered.countDown()
                    check(release.await(10, TimeUnit.SECONDS))
                    currentCoroutineContext().ensureActive()
                    publishes.incrementAndGet()
                    3
                } finally {
                    cleaning.countDown()
                    check(finishCleanup.await(10, TimeUnit.SECONDS))
                }
            }
        }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        check(timed.await() == SessionExportResult.TimedOut)
        repeat(1000) { check(limiter.export { error("Must not start while blocked") } == SessionExportResult.Busy) }
        release.countDown()
        check(withContext(Dispatchers.IO) { cleaning.await(5, TimeUnit.SECONDS) })
        repeat(1000) { check(limiter.export { error("Must not start during cleanup") } == SessionExportResult.Busy) }
        check(publishes.get() == 0)
    } finally { release.countDown(); finishCleanup.countDown() }
    withTimeout(5000) {
        while (limiter.export { 3 } != SessionExportResult.Saved(3)) delay(5)
    }
    repeat(500) { check(limiter.export { 5 } == SessionExportResult.Saved(5)) }
    try { limiter.export { throw IllegalStateException("provider failure") }; error("Exception swallowed") }
    catch (expected: IllegalStateException) { check(expected.message == "provider failure") }
    check(limiter.export { 1 } == SessionExportResult.Saved(1))
    val slow = SessionExportLimiter(10_000)
    val started = CountDownLatch(1)
    val stop = CountDownLatch(1)
    try {
        val cancelled = launch { slow.export { started.countDown(); check(stop.await(10, TimeUnit.SECONDS)); currentCoroutineContext().ensureActive(); 1 }; error("Published cancelled export") }
        check(withContext(Dispatchers.IO) { started.await(5, TimeUnit.SECONDS) })
        withTimeout(2000) { cancelled.cancelAndJoin() }
        check(slow.export { error("Must remain busy") } == SessionExportResult.Busy)
    } finally { stop.countDown() }
    withTimeout(5000) { while (slow.export { 7 } != SessionExportResult.Saved(7)) delay(5) }
    println("Session export: timeout, blocked provider, 2000 busy retries, blocked cleanup, cancellation and recovery checked")
    println("Simulated JVM work only: real Android document providers may behave differently")
}
