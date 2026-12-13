package com.doxaiz.netoptimizer.core.net

import com.doxaiz.netoptimizer.core.session.SessionDnsRetry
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
import java.util.concurrent.atomic.AtomicInteger

/** Simulates uninterruptible platform lookups; makes no network requests. */
fun main() = runBlocking {
    val resolver = BoundedNameResolution(2)
    val entered = CountDownLatch(2)
    val firstRelease = CountDownLatch(1)
    val secondRelease = CountDownLatch(1)
    val published = AtomicInteger()
    val jobs = listOf(firstRelease, secondRelease).map { release ->
        launch {
            resolver.resolve { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); "late" }
            published.incrementAndGet()
        }
    }
    try {
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { jobs.forEach { it.cancelAndJoin() } }
        var unexpectedLookup = false
        check(resolver.resolve { unexpectedLookup = true; "extra" } == null)
        check(!unexpectedLookup && published.get() == 0)
        repeat(1_000) {
            try {
                resolver.resolveWithinOrThrowWhenBusy(1_000) { error("must not start") }
                error("busy resolver appeared available")
            } catch (_: NameResolutionCapacityException) { }
        }
        println("Two cancelled callers returned; 1,000 requests identified as busy without starting lookups")
        firstRelease.countDown()
        val recovered = withTimeout(5_000) {
            var value: String?
            do { value = resolver.resolve { "ok" }; if (value == null) delay(10) } while (value == null)
            value
        }
        check(recovered == "ok" && published.get() == 0)
        check(resolver.resolveWithinOrThrowWhenBusy(1_000) { "ready" } == "ready")
        var failingLookupCalled = false
        check(resolver.resolve<String> { failingLookupCalled = true; throw IllegalStateException() } == null)
        check(failingLookupCalled) { "completed lookup had not released its slot" }
        println("Slot recovered after the blocked lookup returned; late results stayed hidden")
    } finally {
        firstRelease.countDown()
        secondRelease.countDown()
    }
    val timedResolver = BoundedNameResolution(1)
    val timedEntered = CountDownLatch(1)
    val timedRelease = CountDownLatch(1)
    val pending = async {
        timedResolver.resolveWithin(1_000) { timedEntered.countDown(); check(timedRelease.await(8, TimeUnit.SECONDS)); "late" }
    }
    try {
        check(withContext(Dispatchers.IO) { timedEntered.await(5, TimeUnit.SECONDS) })
        check(withTimeout(3_000) { pending.await() } == null)
        var unexpectedlyStarted = false
        check(timedResolver.resolve { unexpectedlyStarted = true; "other" } == null && !unexpectedlyStarted)
        println("Timed-out lookup returns no result and retains its slot until it really ends")
    } finally { timedRelease.countDown() }
    val policy = SessionDnsRetry()
    check(policy.failed() == SessionDnsRetry.Decision(1, 5_000))
    check(policy.failed() == SessionDnsRetry.Decision(2, 10_000))
    check(policy.failed() == SessionDnsRetry.Decision(3, null))
    check(policy.failed() == SessionDnsRetry.Decision(3, null))
    policy.completedSeries()
    check(policy.failed() == SessionDnsRetry.Decision(1, 5_000))
    println("Session retries: 5 and 10 seconds, then pause; a completed series resets the count")
}
