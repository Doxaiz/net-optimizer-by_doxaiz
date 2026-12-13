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

/** Simulated package manager; no installed applications or Android services accessed. */
fun main() = runBlocking {
    val loader = ManualTargetsLoader(BoundedTrafficQueries(1), 1_000)
    val item = StopTarget(10001, "example.app", "Example")
    check(loader.load { listOf(item) } == ManualTargetsResult.Ready(listOf(item)))
    check(loader.load { emptyList() } == ManualTargetsResult.Ready(emptyList()))
    check(loader.load { null } == ManualTargetsResult.Unavailable)
    val entered = CountDownLatch(1)
    val release = CountDownLatch(1)
    val timeout = async {
        loader.load { entered.countDown(); check(release.await(15, TimeUnit.SECONDS)); listOf(item) }
    }
    try {
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        check(withTimeout(3_000) { timeout.await() } == ManualTargetsResult.Busy)
        repeat(1_000) { check(loader.load { error("full loader started another query") } == ManualTargetsResult.Busy) }
    } finally { release.countDown() }
    withTimeout(5_000) {
        while (loader.load { null } == ManualTargetsResult.Busy) delay(10)
    }
    val entered2 = CountDownLatch(1)
    val release2 = CountDownLatch(1)
    val published = AtomicBoolean(false)
    val cancelled = launch {
        loader.load { entered2.countDown(); check(release2.await(10, TimeUnit.SECONDS)); listOf(item) }
        published.set(true)
    }
    try {
        check(withContext(Dispatchers.IO) { entered2.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { cancelled.cancelAndJoin() }
        check(!published.get())
        check(loader.load { error("cancelled call still occupies slot") } == ManualTargetsResult.Busy)
    } finally { release2.countDown() }
    withTimeout(5_000) {
        while (loader.load { listOf(item) } != ManualTargetsResult.Ready(listOf(item))) delay(10)
    }
    check(!published.get())
    println("Manual app list: empty, error, timeout, 1,000 busy retries, cancellation and recovery distinguished")
}
