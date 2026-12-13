package com.doxaiz.netoptimizer.core.cellular

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Simulates a platform call returning after the foreground monitor has restarted. */
fun main() {
    repeat(100) {
        val polls = SignalPollGate()
        val refreshes = CellRefreshGate<String>()
        refreshes.start()
        val old = polls.start()
        val oldRequest = polls.ifCurrent(old) { refreshes.tryStart(0) }!!
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val state = AtomicReference("empty")
        val error = AtomicReference<Throwable?>()
        val worker = Thread {
            try {
                entered.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                polls.ifCurrent(old) { state.set("stale") }
                polls.ifCurrent(old) { refreshes.take() }
            } catch (t: Throwable) { error.set(t) }
        }.apply { isDaemon = true; start() }
        try {
            check(entered.await(5, TimeUnit.SECONDS))
            polls.stop()
            refreshes.stop()
            refreshes.start()
            val current = polls.start()
            refreshes.complete(oldRequest, "stale refresh", 15_000)
            check(refreshes.take() == null)
            val newRequest = polls.ifCurrent(current) { refreshes.tryStart(15_000) }!!
            refreshes.complete(newRequest, "fresh refresh", 15_000)
            polls.ifCurrent(current) { state.set("fresh") }
            release.countDown()
            worker.join(5_000)
            check(!worker.isAlive)
            error.get()?.let { throw AssertionError("worker failed", it) }
            check(state.get() == "fresh")
            check(polls.ifCurrent(current) { refreshes.take() } == "fresh refresh")
        } finally {
            release.countDown()
            polls.stop()
            refreshes.stop()
        }
    }
    println("100 foreground restarts: late poll cannot overwrite state or consume the new refresh")
}
