package com.doxaiz.netoptimizer.core.session

import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    val runner = SessionRegistrationRunner(2)
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val cleanup = CountDownLatch(2)
    val cleanupRelease = CountDownLatch(1)
    val published = AtomicInteger()
    val handles = List(2) {
        runner.start<String> { ready ->
            try {
                entered.countDown(); check(release.await(10, TimeUnit.SECONDS))
                currentCoroutineContext().ensureActive()
                published.incrementAndGet(); ready("network"); awaitCancellation()
            } finally { cleanup.countDown(); check(cleanupRelease.await(10, TimeUnit.SECONDS)) }
        }!!
    }
    try {
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        handles.forEach { check(it.awaitReady(150) == SessionRegistrationResult.TimedOut); it.close() }
        repeat(2_000) { check(runner.start<String> { error("busy") } == null) }
        release.countDown()
        check(withContext(Dispatchers.IO) { cleanup.await(5, TimeUnit.SECONDS) })
        repeat(2_000) { check(runner.start<String> { error("cleanup busy") } == null) }
        check(published.get() == 0)
    } finally { handles.forEach { it.close() }; release.countDown(); cleanupRelease.countDown() }
    val cleanups = AtomicInteger()
    val active = withTimeout(5_000) {
        var found: SessionRegistrationRunner.Handle<String>? = null
        while (found == null) { found = runner.start { ready -> try { ready("network"); awaitCancellation() } finally { cleanups.incrementAndGet() } }; if (found == null) delay(5) }
        found
    }
    check(active.awaitReady(500) == SessionRegistrationResult.Ready("network"))
    active.close()
    withTimeout(5_000) { while (cleanups.get() != 1) delay(5) }
    val failure = runner.start<String> { error("synthetic failure") }!!
    check(failure.awaitReady(2_000) == SessionRegistrationResult.Failed); failure.close()
    val early = runner.start<String> { }!!
    check(early.awaitReady(2_000) == SessionRegistrationResult.Failed); early.close()
    println("Session setup: timeout, cancellation, blocked registration and cleanup, 4000 busy retries and recovery checked")
    println("Synthetic JVM work only: no Android callback, Binder, lifecycle or real session tested")
}
