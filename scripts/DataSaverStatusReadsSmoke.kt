package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

fun main() = runBlocking {
    val caller = Thread.currentThread()
    val reads = DataSaverStatusReads(2, 150)
    check(reads.read { check(Thread.currentThread() != caller); DataSaverStatus.ON } == DataSaverStatus.ON)
    check(reads.read { error("simulated failure") } == DataSaverStatus.UNKNOWN)
    val entered = CountDownLatch(2); val release = CountDownLatch(1); val done = CountDownLatch(2)
    try {
        val tasks = List(2) { async { reads.read {
            try { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)); DataSaverStatus.OFF }
            finally { done.countDown() }
        } } }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        tasks.forEach { check(it.await() == DataSaverStatus.UNKNOWN) }
        repeat(2_000) { check(reads.read { error("busy read started") } == DataSaverStatus.UNKNOWN) }
    } finally { release.countDown() }
    check(withContext(Dispatchers.IO) { done.await(5, TimeUnit.SECONDS) })
    withTimeout(5_000) { while (reads.read { DataSaverStatus.ON_APP_EXEMPT } != DataSaverStatus.ON_APP_EXEMPT) delay(5) }
    val blocked = CountDownLatch(1); val finish = CountDownLatch(1); val escaped = AtomicBoolean(false)
    try {
        val task = launch { reads.read { blocked.countDown(); check(finish.await(10, TimeUnit.SECONDS)); DataSaverStatus.OFF }; escaped.set(true) }
        check(withContext(Dispatchers.IO) { blocked.await(5, TimeUnit.SECONDS) })
        task.cancel(); task.join(); finish.countDown()
        check(!escaped.get())
    } finally { finish.countDown() }
    println("Data Saver status: synthetic timeout, busy, exceptions, cancellation, late completion and recovery checked")
    println("Synthetic JVM calls only; Android Binder and lifecycle are not tested")
}
