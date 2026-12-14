package com.doxaiz.netoptimizer.core.net

import com.doxaiz.netoptimizer.core.session.SessionProbeAction
import com.doxaiz.netoptimizer.core.session.SessionProbePolicy
import com.doxaiz.netoptimizer.core.traffic.LoadProbeMessages
import com.doxaiz.netoptimizer.ui.home.homeCheckSummary
import com.doxaiz.netoptimizer.ui.home.HomeCheckTarget
import com.doxaiz.netoptimizer.ui.home.homeLatencyDetails
import com.doxaiz.netoptimizer.ui.home.homeCopyReport
import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    check(PingTestRunner.budgetMs(6, 0) == 48_000L)
    check(PingTestRunner.budgetMs(6, 1000) == 54_000L)
    check(PingTestRunner.budgetMs(Int.MAX_VALUE, 10_000) == 600_000L)
    for ((attempts, interval) in listOf(0 to 0L, -1 to 0L, 1 to -1L, 1 to 10_001L)) {
        try { PingTestRunner.budgetMs(attempts, interval); error("Invalid budget accepted") } catch (_: IllegalArgumentException) { }
    }
    val target = PingTarget("Synthetic", "example.com", 443, "")
    check(HomeCheckTarget.restore(null) == HomeCheckTarget.YANDEX)
    check(HomeCheckTarget.restore("unknown") == HomeCheckTarget.YANDEX)
    check(HomeCheckTarget.restore("TELEGRAM") == HomeCheckTarget.TELEGRAM)
    check(HomeCheckTarget.entries.map { it.host }.distinct().size == 3)
    HomeCheckTarget.entries.forEach { choice ->
        val measured = PingResult(choice.pingTarget(), 50, 0, 0, true, 6, 6, PingStatus.COMPLETED)
        val summary = homeCheckSummary(measured)
        check(summary.hasMeasurement && choice.label in summary.explanation && "TCP" in summary.explanation)
        check("играх может отличаться" in summary.explanation && choice.pingTarget().port == 443)
        check(choice.label in homeCheckSummary(measured.copy(status = PingStatus.RESOLUTION_FAILED)).explanation)
    }
    val full = PingResult(target, 30, 8, 0, true, 6, 6, PingStatus.COMPLETED, 25, 60)
    check(homeLatencyDetails(full)?.distribution == "Медиана: 25 мс · максимум: 60 мс.")
    check(homeLatencyDetails(full)?.spread?.contains("8 мс") == true)
    check(homeLatencyDetails(full)?.partialNotice == null)
    val partial = full.copy(successfulAttempts = 3, lossPercent = 50)
    check(homeLatencyDetails(partial)?.partialNotice?.contains("не потеря пакетов") == true)
    val one = full.copy(successfulAttempts = 1, lossPercent = 83, jitterMs = -1, medianMs = null, maximumMs = null)
    check(homeLatencyDetails(one)?.spread == null && homeLatencyDetails(one)?.distribution == null)
    check(homeLatencyDetails(full.copy(status = PingStatus.TIMED_OUT)) == null)
    check(homeLatencyDetails(full.copy(maximumMs = 10)) == null)
    val report = homeCopyReport(partial, 1_000, 61_000)!!
    check("Synthetic" in report && "3/6" in report && "1 мин назад" in report && "не пинг игры" in report)
    check("Медиана: 25 мс" in report && "не потеря пакетов" in report)
    check("возраст неизвестен" in homeCopyReport(one, 2_000, 1_000)!!)
    check(homeCopyReport(full.copy(status = PingStatus.TIMED_OUT), 0, 10) == null)
    val runner = PingTestRunner(2)
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val cleanup = CountDownLatch(2)
    val cleanupRelease = CountDownLatch(1)
    val resolveCalls = AtomicInteger()
    val progressCalls = AtomicInteger()
    try {
        val jobs = List(2) { async {
            runner.run(150) {
                try {
                    PingMeasurementPlan.run(target, 6,
                        sameNetwork = { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); true },
                        batteryOk = { true }, resolve = { resolveCalls.incrementAndGet(); "address" },
                        connect = { 10 }, onProgress = { _, _ -> progressCalls.incrementAndGet() })
                } finally { cleanup.countDown(); check(cleanupRelease.await(10, TimeUnit.SECONDS)) }
            }
        } }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        jobs.forEach { check(it.await() == PingTestOutcome.TimedOut) }
        repeat(1000) { check(runner.run(500) { error("must not start") } == PingTestOutcome.Busy) }
        release.countDown()
        check(withContext(Dispatchers.IO) { cleanup.await(5, TimeUnit.SECONDS) })
        repeat(1000) { check(runner.run(500) { error("cleanup pending") } == PingTestOutcome.Busy) }
        check(resolveCalls.get() == 0 && progressCalls.get() == 0)
    } finally { release.countDown(); cleanupRelease.countDown() }
    withTimeout(5_000) { while (runner.run(500) { 3 } != PingTestOutcome.Value(3)) delay(5) }
    repeat(500) { check(runner.run(500) { it } == PingTestOutcome.Value(it)) }
    val timed = PingMeasurementPlan.result(target, emptyList(), PingStatus.TIMED_OUT)
    check(timed.avgMs == -1 && timed.lossPercent == -1 && timed.attemptsMade == 0 && timed.validity() == PingResultValidity.INVALID)
    check(SessionProbePolicy.run { timed }.action == SessionProbeAction.PAUSE_TIMEOUT)
    check(!homeCheckSummary(timed).hasMeasurement && homeCheckSummary(timed).headline == "Проверка не завершилась")
    check("вовремя" in LoadProbeMessages.unsuccessful(PingStatus.TIMED_OUT, PingResultValidity.INVALID, false))
    val started = CompletableDeferred<Unit>()
    val unblock = CompletableDeferred<Unit>()
    val late = AtomicInteger()
    val task = launch {
        runner.run(5_000) {
            withContext(NonCancellable) { started.complete(Unit); unblock.await() }
            currentCoroutineContext().ensureActive()
            late.incrementAndGet()
        }
        error("Cancelled result escaped")
    }
    started.await(); task.cancel(); unblock.complete(Unit); withTimeout(2_000) { task.join() }
    check(late.get() == 0)
    println("Ping test: budget, blocked checks, 2000 busy retries, timeout, late cancellation and honest UI states checked")
    println("Synthetic JVM work only: no Android Binder, real cellular network or game ping tested")
}
