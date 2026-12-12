package com.doxaiz.netoptimizer.core.traffic

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

fun main() {
    fun sample(t: Long, n: Long) = MobileCounters(1, t, n, n)
    repeat(100) {
        val tracker = MobileRateContinuity()
        val old = tracker.token()
        check(tracker.record(sample(1_000, 100), old) == null)
        check(tracker.record(sample(3_000, 200), old) == MobileRate(50.0, 50.0))
        val entered = CountDownLatch(1)
        val changed = CountDownLatch(1)
        val callback = Thread {
            check(entered.await(5, TimeUnit.SECONDS))
            tracker.networkChanged()
            tracker.networkChanged() // Network lost then returned with the same handle.
            changed.countDown()
        }.apply { isDaemon = true; start() }
        entered.countDown()
        check(changed.await(5, TimeUnit.SECONDS))
        check(!tracker.current(old))
        check(tracker.record(sample(5_000, 300), old) == null)
        val fresh = tracker.token()
        check(tracker.record(sample(7_000, 400), fresh) == null)
        check(tracker.record(sample(9_000, 500), fresh) == MobileRate(50.0, 50.0))
        check(tracker.record(sample(11_000, 500), fresh) == MobileRate(0.0, 0.0))
        check(tracker.record(null, fresh) == null)
        check(tracker.record(sample(13_000, 600), fresh) == null)
        callback.join(5_000)
        check(!callback.isAlive)
    }
    println("100 network interruptions during counter reads: stale baselines dropped; zero/missing remain distinct")
}
