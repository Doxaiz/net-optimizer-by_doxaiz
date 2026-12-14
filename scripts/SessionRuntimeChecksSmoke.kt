package com.doxaiz.netoptimizer.core.session

import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    val checks = SessionRuntimeChecks(2, 150)
    val guard = SessionNetworkGuard("mobile")
    check(checks.sameNetwork(guard) { "mobile" })
    check(!checks.sameNetwork(guard) { "other" })
    check(!checks.sameNetwork(guard) { error("unavailable") })
    check(checks.batteryOk { true } == true)
    check(checks.batteryOk { false } == false)
    check(checks.batteryOk { error("unavailable") } == null)
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val cleanup = CountDownLatch(2)
    val finishCleanup = CountDownLatch(1)
    val later = AtomicInteger()
    try {
        val calls = List(2) { async {
            checks.sameNetwork(guard) {
                try { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); later.incrementAndGet(); "mobile" }
                finally { cleanup.countDown(); check(finishCleanup.await(10, TimeUnit.SECONDS)) }
            }
        } }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        calls.forEach { check(!it.await()) }
        repeat(1000) { check(!checks.sameNetwork(guard) { error("busy") }); check(checks.batteryOk { error("busy") } == null) }
        guard.lost("mobile")
        release.countDown()
        check(withContext(Dispatchers.IO) { cleanup.await(5, TimeUnit.SECONDS) })
        check(!checks.sameNetwork(guard) { error("cleanup") })
    } finally { release.countDown(); finishCleanup.countDown() }
    withTimeout(5_000) { while (checks.batteryOk { true } != true) delay(5) }
    check(guard.wasChanged() && !checks.sameNetwork(guard) { "mobile" } && later.get() == 2)
    val invalidated = SessionNetworkGuard("mobile")
    val started = CompletableDeferred<Unit>()
    val unblock = CompletableDeferred<Unit>()
    val changing = async { checks.sameNetwork(invalidated) { started.complete(Unit); unblock.await(); "mobile" } }
    started.await(); invalidated.lost("mobile"); unblock.complete(Unit)
    check(!changing.await())
    println("Session runtime: bounded network and battery checks, invalidation races, timeout and 2000 busy calls checked")
    println("Synthetic JVM calls only; session startup, real Android Binder and physical networks not tested")
}
