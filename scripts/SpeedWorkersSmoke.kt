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

fun main() = runBlocking {
    val workers = BoundedSpeedWorkers(2)
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val cancelled = AtomicInteger()
    val published = AtomicInteger()
    val jobs = List(2) {
        launch {
            workers.run(onFull = { "busy" }, onCancel = { cancelled.incrementAndGet() }) {
                entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); "late"
            }
            published.incrementAndGet()
        }
    }
    try {
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { jobs.forEach { it.cancelAndJoin() } }
        check(cancelled.get() == 2 && published.get() == 0)
        var started = false
        check(workers.run(onFull = { "busy" }, onCancel = {}) { started = true; "wrong" } == "busy")
        check(!started)
    } finally { release.countDown() }
    withTimeout(5_000) {
        var value: String
        do {
            value = workers.run(onFull = { "busy" }, onCancel = {}) { "ok" }
            if (value == "busy") delay(10)
        } while (value == "busy")
    }
    val single = BoundedSpeedWorkers(1)
    check(runCatching { single.run(onFull = { "busy" }, onCancel = {}) { error("expected") } }.isFailure)
    repeat(1_000) { check(single.run(onFull = { "busy" }, onCancel = {}) { "ok" } == "ok") }
    check(published.get() == 0)
    println("Cancelled blocked workers retain capacity; late data discarded; 1,000 sequential starts succeed")
}
