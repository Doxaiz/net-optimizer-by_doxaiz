package com.doxaiz.netoptimizer.core.traffic

import com.doxaiz.netoptimizer.core.net.NetworkConditionQueries
import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    var foreground = true
    var ready = true
    var network: String? = "mobile-A"
    var sent = 0
    suspend fun attempt() = StopCommandGuard.run("mobile-A", { foreground }, { network }, { true }, { ready }) { sent++; true }
    check(attempt() == StopCommandResult.SENT && sent == 1)
    network = null; check(attempt() == StopCommandResult.NETWORK_UNKNOWN_OR_CHANGED && sent == 1)
    network = "mobile-B"; check(attempt() == StopCommandResult.NETWORK_UNKNOWN_OR_CHANGED && sent == 1)
    network = "mobile-A"; foreground = false; check(attempt() == StopCommandResult.BACKGROUND && sent == 1)
    foreground = true; ready = false; check(attempt() == StopCommandResult.SHIZUKU_UNAVAILABLE && sent == 1)
    ready = true
    check(StopCommandGuard.run("mobile-A", { foreground }, { foreground = false; "mobile-A" }, { true }, { ready }) { sent++; true } == StopCommandResult.BACKGROUND)
    check(sent == 1); foreground = true
    check(StopCommandGuard.run("mobile-A", { foreground }, { network }, { true }, { ready }) { sent++; false } == StopCommandResult.FAILED)
    check(sent == 2)
    check(StopCommandGuard.run("mobile-A", { true }, { "mobile-A" }, { false }, { true }) { sent++; true } == StopCommandResult.PROTECTED_OR_CHANGED)
    var networkReads = 0
    check(StopCommandGuard.run("mobile-A", { true }, { if (++networkReads == 1) "mobile-A" else "mobile-B" }, { true }, { true }) { sent++; true } == StopCommandResult.NETWORK_UNKNOWN_OR_CHANGED)
    check(networkReads == 2 && sent == 2)
    val queries = NetworkConditionQueries(1, 100)
    val entered = CountDownLatch(1)
    val release = CountDownLatch(1)
    val returned = CountDownLatch(1)
    val lateSent = AtomicInteger()
    try {
        val result = async {
            StopCommandGuard.run("mobile-A", { true }, {
                queries.read {
                    entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); returned.countDown()
                    "mobile-A" // Simulated system call ignores cancellation.
                }
            }, { true }, { true }) { lateSent.incrementAndGet(); true }
        }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        check(result.await() == StopCommandResult.NETWORK_UNKNOWN_OR_CHANGED)
        check(lateSent.get() == 0)
        repeat(1000) {
            check(StopCommandGuard.run("mobile-A", { true }, { queries.read<String> { error("slot still held") } }, { true }, { true }) {
                lateSent.incrementAndGet(); true
            } == StopCommandResult.NETWORK_UNKNOWN_OR_CHANGED)
        }
    } finally { release.countDown() }
    check(withContext(Dispatchers.IO) { returned.await(5, TimeUnit.SECONDS) })
    withTimeout(5_000) { while (queries.read { "ok" } != "ok") delay(5) }
    check(lateSent.get() == 0)
    val gate = CompletableDeferred<Unit>()
    val started = CompletableDeferred<Unit>()
    val published = AtomicInteger()
    val cancelled = launch {
        StopCommandGuard.run("mobile-A", { true }, {
            withContext(NonCancellable) { started.complete(Unit); gate.await() }; "mobile-A"
        }, { true }, { true }) { published.incrementAndGet(); true }
    }
    started.await(); cancelled.cancel(); gate.complete(Unit); withTimeout(2_000) { cancelled.join() }
    check(published.get() == 0)
    val protectionEntered = CompletableDeferred<Unit>()
    val protectionRelease = CompletableDeferred<Unit>()
    val cancelledProtection = launch {
        StopCommandGuard.run("mobile-A", { true }, { "mobile-A" }, {
            withContext(NonCancellable) { protectionEntered.complete(Unit); protectionRelease.await() }
            true
        }, { true }) { published.incrementAndGet(); true }
    }
    protectionEntered.await(); cancelledProtection.cancel(); protectionRelease.complete(Unit)
    withTimeout(2_000) { cancelledProtection.join() }
    check(published.get() == 0)
    println("Stop guard: changed/unknown network, background, unavailable Shizuku, timeout, 1000 busy retries and cancellation fail closed")
    println("Synthetic operations only: no Shizuku, app stop, Android lifecycle or device tested")
}
