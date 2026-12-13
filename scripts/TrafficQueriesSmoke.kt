package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Simulates a cancelled Android binder call and slow cleanup; no Android service is contacted. */
fun main() = runBlocking {
    val runner = BoundedTrafficQueries(1)
    val entered = CountDownLatch(1)
    val release = CountDownLatch(1)
    val cleanupEntered = CountDownLatch(1)
    val cleanupRelease = CountDownLatch(1)
    val published = AtomicInteger()
    val job = launch {
        runner.run(onFull = { "busy" }) {
            try {
                entered.countDown(); check(release.await(15, TimeUnit.SECONDS))
                currentCoroutineContext().ensureActive()
                "stale"
            } finally {
                cleanupEntered.countDown(); check(cleanupRelease.await(15, TimeUnit.SECONDS))
            }
        }
        published.incrementAndGet()
    }
    try {
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { job.cancelAndJoin() }
        repeat(1_000) { check(runner.run(onFull = { "busy" }, work = { error("unexpected") }) == "busy") }
        release.countDown()
        check(withContext(Dispatchers.IO) { cleanupEntered.await(5, TimeUnit.SECONDS) })
        repeat(1_000) { check(runner.run(onFull = { "busy" }, work = { error("unexpected") }) == "busy") }
        check(published.get() == 0)
        println("Cancelled query retains capacity during blocked binder and cleanup across 2,000 retries")
    } finally { release.countDown(); cleanupRelease.countDown() }
    withTimeout(5_000) {
        while (runner.run(onFull = { false }, work = { true }) == false) delay(10)
    }
    check(published.get() == 0)
    try {
        runner.run(onFull = { "busy" }, work = { throw IllegalStateException("test") })
        error("failure was swallowed")
    } catch (_: IllegalStateException) { }
    withTimeout(5_000) {
        while (runner.run(onFull = { false }, work = { true }) == false) delay(10)
    }
    println("Slots recover and late results remain hidden; worker failures propagate")
    val timeoutRunner = BoundedTrafficQueries(1)
    val timeoutEntered = CountDownLatch(1)
    val timeoutRelease = CountDownLatch(1)
    val timed = async {
        withTimeoutOrNull(1_000) {
            timeoutRunner.run(onFull = { "busy" }) {
                timeoutEntered.countDown(); check(timeoutRelease.await(10, TimeUnit.SECONDS)); "late"
            }
        }
    }
    try {
        check(withContext(Dispatchers.IO) { timeoutEntered.await(5, TimeUnit.SECONDS) })
        check(withTimeout(3_000) { timed.await() } == null)
        repeat(1_000) { check(timeoutRunner.run(onFull = { "busy" }, work = { "unexpected" }) == "busy") }
    } finally { timeoutRelease.countDown() }
    withTimeout(5_000) { while (!timeoutRunner.run(onFull = { false }, work = { true })) delay(10) }
    println("Timeout returns without a result and retains the slot until the system call returns")
    val fastRunner = BoundedTrafficQueries(2)
    repeat(1_000) {
        val fastJob = launch(start = CoroutineStart.UNDISPATCHED) {
            fastRunner.run(onFull = { }, work = { })
        }
        fastJob.cancelAndJoin()
    }
    withTimeout(5_000) {
        while (!fastRunner.run(onFull = { false }, work = { true })) delay(10)
    }
    repeat(1_000) { check(fastRunner.run(onFull = { 0 }, work = { 1 }) == 1) }
    println("1,000 immediate cancellations and 1,000 sequential reads leave no leaked slots")


}
