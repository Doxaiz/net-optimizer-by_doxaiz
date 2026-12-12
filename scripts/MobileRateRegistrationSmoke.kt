package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

fun main() = runBlocking {
    var attempts = 0
    var missing = 0
    val result = withTimeout(3_000) {
        MobileRateRegistration.await(retryMs = 10, register = {
            attempts++
            if (attempts < 4) null else "registered"
        }, onUnavailable = { missing++ })
    }
    check(result == "registered" && attempts == 4 && missing == 3)
    val cancelledAttempts = AtomicInteger()
    var published = false
    val job = launch {
        MobileRateRegistration.await<String>(retryMs = 10_000, register = { cancelledAttempts.incrementAndGet(); null }, onUnavailable = {})
        published = true
    }
    while (cancelledAttempts.get() == 0) yield()
    withTimeout(2_000) { job.cancelAndJoin() }
    check(cancelledAttempts.get() == 1 && !published)
    val entered = CountDownLatch(1)
    val release = CountDownLatch(1)
    val unregistered = AtomicInteger()
    val running = launch(Dispatchers.IO) {
        val registered = MobileRateRegistration.await(register = {
            entered.countDown(); check(release.await(5, TimeUnit.SECONDS)); "registered"
        }, onUnavailable = {})
        try { currentCoroutineContext().ensureActive() } finally { if (registered == "registered") unregistered.incrementAndGet() }
    }
    try {
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        running.cancel()
    } finally { release.countDown() }
    withTimeout(2_000) { running.join() }
    check(unregistered.get() == 1)
    println("Mobile rate registration retries, stops on cancellation and cleans up a late registration")
}
