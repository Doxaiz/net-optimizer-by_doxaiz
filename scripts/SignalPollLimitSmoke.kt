package com.doxaiz.netoptimizer.core.cellular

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
    val polls = BoundedSignalPolls(2, retryMs = 10)
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val published = AtomicInteger()
    val started = AtomicInteger()
    val blocked = List(2) {
        launch(Dispatchers.IO) {
            polls.run { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)) }
            published.incrementAndGet()
        }
    }
    try {
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        blocked.forEach { it.cancel() }
        repeat(100) {
            val waiting = launch(Dispatchers.IO) { polls.run { started.incrementAndGet() } }
            delay(2)
            withTimeout(2_000) { waiting.cancelAndJoin() }
        }
        check(started.get() == 0 && published.get() == 0)
    } finally { release.countDown() }
    withTimeout(5_000) { blocked.forEach { it.join() } }
    check(withTimeout(5_000) { polls.run { "fresh" } } == "fresh")
    check(runCatching { polls.run { error("expected") } }.isFailure)
    repeat(100) { check(polls.run { it } == it) }
    check(published.get() == 0)
    println("Two blocked modem calls bounded across 100 cancelled restarts; fresh polling recovers")
}
