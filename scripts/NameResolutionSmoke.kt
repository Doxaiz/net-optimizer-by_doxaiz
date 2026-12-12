package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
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
        println("Two cancelled callers returned; outstanding lookups stayed within the limit")
        firstRelease.countDown()
        val recovered = withTimeout(5_000) {
            var value: String?
            do { value = resolver.resolve { "ok" }; if (value == null) delay(10) } while (value == null)
            value
        }
        check(recovered == "ok" && published.get() == 0)
        var failingLookupCalled = false
        check(resolver.resolve<String> { failingLookupCalled = true; throw IllegalStateException() } == null)
        check(failingLookupCalled) { "completed lookup had not released its slot" }
        println("Slot recovered after the blocked lookup returned; late results stayed hidden")
    } finally {
        firstRelease.countDown()
        secondRelease.countDown()
    }
}
