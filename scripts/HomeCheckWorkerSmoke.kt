package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.dns.DnsServer
import com.doxaiz.netoptimizer.core.net.*
import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    val target = PingTarget("Synthetic", "example.com", 443, "")
    val ping = PingResult(target, 30, 2, 0, true, 6, 6, PingStatus.COMPLETED)
    val dns = DnsServer("Test DNS", "1.1.1.1", "", 25, 5)
    val normal = HomeCheckPlan.run({ true }, true, { ping }, { listOf(dns) })
    check(normal == HomeCheckOutcome.Completed(ping, HomeDnsSummary(25, listOf("Test DNS"))))
    val dnsCalls = AtomicInteger()
    val withoutDns = HomeCheckPlan.run({ true }, false, { ping }, { dnsCalls.incrementAndGet(); listOf(dns) })
    check(withoutDns == HomeCheckOutcome.Completed(ping, null) && dnsCalls.get() == 0)
    val withDns = HomeCheckPlan.run({ true }, true, { ping }, { dnsCalls.incrementAndGet(); listOf(dns) })
    check(withDns == normal && dnsCalls.get() == 1)
    dnsCalls.set(0)
    val timed = ping.copy(status = PingStatus.TIMED_OUT)
    check(HomeCheckPlan.run({ true }, true, { timed }, { dnsCalls.incrementAndGet(); listOf(dns) }) == HomeCheckOutcome.Completed(timed, null))
    check(dnsCalls.get() == 0)
    val runner = PingTestRunner(2)
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val cleaning = CountDownLatch(2)
    val cleanupRelease = CountDownLatch(1)
    val pingCalls = AtomicInteger()
    try {
        val tasks = List(2) { async {
            runner.run(150) {
                try {
                    HomeCheckPlan.run(
                        sameNetwork = { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); true },
                        includeDns = true,
                        ping = { pingCalls.incrementAndGet(); ping },
                        dns = { dnsCalls.incrementAndGet(); listOf(dns) })
                } finally { cleaning.countDown(); check(cleanupRelease.await(10, TimeUnit.SECONDS)) }
            }
        } }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        tasks.forEach { check(it.await() == PingTestOutcome.TimedOut) }
        repeat(1000) { check(runner.run(500) { error("blocked") } == PingTestOutcome.Busy) }
        release.countDown()
        check(withContext(Dispatchers.IO) { cleaning.await(5, TimeUnit.SECONDS) })
        repeat(1000) { check(runner.run(500) { error("cleanup") } == PingTestOutcome.Busy) }
        check(pingCalls.get() == 0 && dnsCalls.get() == 0)
    } finally { release.countDown(); cleanupRelease.countDown() }
    withTimeout(5_000) { while (runner.run(500) { 1 } != PingTestOutcome.Value(1)) delay(5) }
    val started = CompletableDeferred<Unit>()
    val unblock = CompletableDeferred<Unit>()
    val cancelled = launch {
        HomeCheckPlan.run({ true }, true, { ping }, { dnsCalls.incrementAndGet(); listOf(dns) }, {
            withContext(NonCancellable) { started.complete(Unit); unblock.await() }
        })
        error("Cancelled home result escaped")
    }
    started.await(); cancelled.cancel(); unblock.complete(Unit); withTimeout(2_000) { cancelled.join() }
    check(dnsCalls.get() == 0)
    println("Home check: guarded phases, timeouts, blocked cleanup, 2000 busy retries and cancellation checked")
    println("Synthetic JVM operations only: no Android callback, modem, DNS traffic or UI rendered")
}
