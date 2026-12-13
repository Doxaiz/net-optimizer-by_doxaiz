package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    val queries = MobileCounterQueries(2, 150)
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val cleaning = CountDownLatch(2)
    val finish = CountDownLatch(1)
    val published = AtomicInteger()
    try {
        val reads = List(2) {
            async { queries.read {
                try {
                    entered.countDown(); check(release.await(10, TimeUnit.SECONDS))
                    currentCoroutineContext().ensureActive(); published.incrementAndGet(); 99
                } finally { cleaning.countDown(); check(finish.await(10, TimeUnit.SECONDS)) }
            } }
        }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        reads.forEach { check(it.await() == MobileCounterQueryResult.TimedOut) }
        repeat(1000) { check(queries.read { error("Busy worker must not start") } == MobileCounterQueryResult.Busy) }
        val continuity = MobileRateContinuity()
        val token = continuity.token()
        check(continuity.record(MobileCounters(1, 1_000, 0, 0), token) == null)
        check(continuity.record(null, token) == null) // busy / timeout invalidates baseline
        check(continuity.record(MobileCounters(1, 3_000, 100, 100), token) == null)
        release.countDown()
        check(withContext(Dispatchers.IO) { cleaning.await(5, TimeUnit.SECONDS) })
        repeat(1000) { check(queries.read { error("Cleanup must hold slot") } == MobileCounterQueryResult.Busy) }
        check(published.get() == 0)
    } finally { release.countDown(); finish.countDown() }
    withTimeout(5_000) { while (queries.read { 7 } != MobileCounterQueryResult.Value(7)) delay(5) }
    check(queries.read<String?> { null } == MobileCounterQueryResult.Value(null))
    repeat(500) { check(queries.read { it } == MobileCounterQueryResult.Value(it)) }
    try { queries.read { throw IllegalStateException("read error") }; error("Exception swallowed") }
    catch (e: IllegalStateException) { check(e.message == "read error") }
    check(queries.read { 1 } == MobileCounterQueryResult.Value(1))
    // A system call may ignore cancellation and return a plausible but obsolete counter.
    val uncooperative = MobileCounterQueries(1, 100)
    val systemEntered = CountDownLatch(1)
    val systemRelease = CountDownLatch(1)
    val systemReturned = CountDownLatch(1)
    val publishedLate = AtomicInteger()
    try {
        val response = async {
            val result = uncooperative.read {
                systemEntered.countDown()
                check(systemRelease.await(10, TimeUnit.SECONDS))
                systemReturned.countDown()
                999 // deliberately do not check cancellation
            }
            if (result is MobileCounterQueryResult.Value) publishedLate.incrementAndGet()
            result
        }
        check(withContext(Dispatchers.IO) { systemEntered.await(5, TimeUnit.SECONDS) })
        check(response.await() == MobileCounterQueryResult.TimedOut)
        check(uncooperative.read { error("Must not overlap") } == MobileCounterQueryResult.Busy)
    } finally { systemRelease.countDown() }
    check(withContext(Dispatchers.IO) { systemReturned.await(5, TimeUnit.SECONDS) })
    withTimeout(5_000) { while (uncooperative.read { 1 } != MobileCounterQueryResult.Value(1)) delay(5) }
    check(publishedLate.get() == 0)
    val cancelQueries = MobileCounterQueries(1, 10_000)
    val entered2 = CountDownLatch(1)
    val release2 = CountDownLatch(1)
    try {
        val task = launch { cancelQueries.read { entered2.countDown(); check(release2.await(10, TimeUnit.SECONDS)); currentCoroutineContext().ensureActive(); 1 }; error("Cancelled value escaped") }
        check(withContext(Dispatchers.IO) { entered2.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { task.cancelAndJoin() }
        check(cancelQueries.read { error("Cancelled worker still blocked") } == MobileCounterQueryResult.Busy)
    } finally { release2.countDown() }
    withTimeout(5_000) { while (cancelQueries.read { 1 } != MobileCounterQueryResult.Value(1)) delay(5) }
    println("Mobile counters: timeout, two blocked reads, 2000 busy retries, cleanup, uncooperative late values, cancellation and baseline reset checked")
    println("Synthetic JVM simulation only; does not test Android Binder or vendor counters")
}
