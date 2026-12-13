package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

fun main() = runBlocking {
    for (reason in MobileLoadFailure.entries) {
        val expected = MobileLoadResult.Failure(reason)
        check(MobileLoadProbePolicy.run { expected } == expected)
    }
    val samples = List(6) { MobileCounters(4, it * 2000L, it * 100L, it * 50L) }
    val expected = MobileLoadResult.Success(requireNotNull(MobileLoadWindow.result(samples)))
    check(MobileLoadProbePolicy.run { expected } == expected)
    check(MobileLoadProbePolicy.run { throw IllegalStateException("vendor failure") } ==
        MobileLoadResult.Failure(MobileLoadFailure.COUNTERS_UNAVAILABLE))
    try { MobileLoadProbePolicy.run { throw CancellationException("cancel") }; error("Cancellation swallowed") }
    catch (_: CancellationException) { }
    val entered = CompletableDeferred<Unit>()
    val release = CompletableDeferred<Unit>()
    val published = AtomicBoolean(false)
    val job = launch {
        MobileLoadProbePolicy.run {
            withContext(NonCancellable) { entered.complete(Unit); release.await() }
            expected
        }
        published.set(true)
    }
    entered.await(); job.cancel(); release.complete(Unit)
    withTimeout(2_000) { job.join() }
    check(!published.get())
    println("Mobile load probe: success, all failure states, vendor exception and late cancelled result checked")
}
