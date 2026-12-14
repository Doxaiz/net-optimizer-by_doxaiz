package com.doxaiz.netoptimizer.core.session

import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    val reads = SessionDraftReads(2, 150)
    check(reads.read { "draft" } == SessionDraftReadResult.Value("draft"))
    check(reads.read<String?> { null } == SessionDraftReadResult.Value(null))
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val cleanup = CountDownLatch(2)
    val finishCleanup = CountDownLatch(1)
    val late = AtomicInteger()
    try {
        val jobs = List(2) { async { reads.read {
            try { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); late.incrementAndGet(); "old draft" }
            finally { cleanup.countDown(); check(finishCleanup.await(10, TimeUnit.SECONDS)) }
        } } }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        jobs.forEach { check(it.await() == SessionDraftReadResult.TimedOut) }
        repeat(1000) { check(reads.read { error("busy") } == SessionDraftReadResult.Busy) }
        release.countDown()
        check(withContext(Dispatchers.IO) { cleanup.await(5, TimeUnit.SECONDS) })
        repeat(1000) { check(reads.read { error("cleanup") } == SessionDraftReadResult.Busy) }
    } finally { release.countDown(); finishCleanup.countDown() }
    withTimeout(5_000) { while (reads.read { "new" } != SessionDraftReadResult.Value("new")) delay(5) }
    check(late.get() == 2)
    val started = CompletableDeferred<Unit>()
    val unblock = CompletableDeferred<Unit>()
    var escaped = false
    val task = launch {
        reads.read { withContext(NonCancellable) { started.complete(Unit); unblock.await() }; "old" }
        escaped = true
    }
    started.await(); task.cancel(); unblock.complete(Unit); withTimeout(5_000) { task.join() }
    check(!escaped)
    println("Session draft reads: timeout, late results, cancellation, blocked cleanup, 2000 busy retries and recovery checked")
    println("Synthetic JVM data only; no Android SharedPreferences, real lifecycle or disk tested")
}
