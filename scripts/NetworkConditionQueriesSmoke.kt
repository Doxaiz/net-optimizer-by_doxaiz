package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    val queries = NetworkConditionQueries(2, 150)
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val cleaning = CountDownLatch(2)
    val cleanupRelease = CountDownLatch(1)
    val returned = AtomicInteger()
    try {
        val reads = List(2) { async { queries.read {
            try {
                entered.countDown(); check(release.await(10, TimeUnit.SECONDS))
                returned.incrementAndGet(); "late" // Deliberately ignore coroutine cancellation.
            } finally { cleaning.countDown(); check(cleanupRelease.await(10, TimeUnit.SECONDS)) }
        } } }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        reads.forEach { check(it.await() == null) }
        repeat(1000) { check(queries.read<String> { error("must not start while full") } == null) }
        release.countDown()
        check(withContext(Dispatchers.IO) { cleaning.await(5, TimeUnit.SECONDS) })
        repeat(1000) { check(queries.read<String> { error("cleanup must retain slots") } == null) }
        check(returned.get() == 2)
    } finally { release.countDown(); cleanupRelease.countDown() }
    withTimeout(5_000) { while (queries.read { "ready" } != "ready") delay(5) }
    check(queries.read<String> { null } == null)
    check(queries.read<String> { throw IllegalStateException("vendor error") } == null)
    repeat(500) { check(queries.read { it } == it) }
    val only = NetworkConditionQueries(1, 10_000)
    val started = CountDownLatch(1)
    val unblock = CountDownLatch(1)
    val published = AtomicInteger()
    try {
        val task = launch {
            only.read { started.countDown(); check(unblock.await(10, TimeUnit.SECONDS)); "late" }
            published.incrementAndGet()
        }
        check(withContext(Dispatchers.IO) { started.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { task.cancelAndJoin() }
        check(only.read<String> { error("cancelled system call still owns slot") } == null)
    } finally { unblock.countDown() }
    withTimeout(5_000) { while (only.read { 1 } != 1) delay(5) }
    check(published.get() == 0)
    println("Network conditions: timeouts, 2000 busy retries, blocked cleanup, ignored cancellation and recovery checked")
    println("Synthetic JVM calls only; not a test of Android network services or a physical device")
}
