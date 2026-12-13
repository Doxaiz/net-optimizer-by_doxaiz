package com.doxaiz.netoptimizer.ui.home

import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    val queries = ConnectionReadinessQueries(2, 150)
    val expected = ConnectionReadiness(true, false, null)
    check(queries.read { expected } == expected)
    check(queries.read { error("synthetic failure") } == null)
    val started = CountDownLatch(2)
    val release = CountDownLatch(1)
    val cleanup = CountDownLatch(2)
    val releaseCleanup = CountDownLatch(1)
    val completed = AtomicInteger()
    try {
        val calls = List(2) { async {
            queries.read {
                try {
                    started.countDown(); check(release.await(10, TimeUnit.SECONDS))
                    completed.incrementAndGet(); expected
                } finally { cleanup.countDown(); check(releaseCleanup.await(10, TimeUnit.SECONDS)) }
            }
        } }
        check(withContext(Dispatchers.IO) { started.await(5, TimeUnit.SECONDS) })
        calls.forEach { check(it.await() == null) }
        repeat(1000) { check(queries.read { error("busy") } == null) }
        release.countDown()
        check(withContext(Dispatchers.IO) { cleanup.await(5, TimeUnit.SECONDS) })
        repeat(1000) { check(queries.read { error("cleanup") } == null) }
    } finally { release.countDown(); releaseCleanup.countDown() }
    withTimeout(5_000) { while (queries.read { expected } != expected) delay(5) }
    check(completed.get() == 2) // late values were not returned to their callers
    val entered = CountDownLatch(1)
    val unblock = CountDownLatch(1)
    try {
        val call = async { queries.read { entered.countDown(); check(unblock.await(10, TimeUnit.SECONDS)); expected } }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        call.cancel()
        check(runCatching { call.await() }.exceptionOrNull() is CancellationException)
    } finally { unblock.countDown() }
    println("Readiness: timeout, errors, cancellation, 2000 busy retries, late work and recovery checked")
    println("Synthetic JVM calls only: no Android settings, UI, or mobile network checked")
}
