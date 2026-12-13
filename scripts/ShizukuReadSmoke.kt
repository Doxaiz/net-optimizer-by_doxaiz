package com.doxaiz.netoptimizer.core.shizuku

import kotlinx.coroutines.*
import java.io.IOException
import java.io.Reader
import java.io.StringReader
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

fun main() = runBlocking {
    val normal = "Restrict background status: enabled\n"
    check(ShizukuStatusOutput.read(StringReader(normal)) == normal)
    check(ShizukuStatusOutput.read(StringReader("x".repeat(512)))?.length == 512)
    check(ShizukuStatusOutput.read(StringReader("x".repeat(513))) == null)
    val random = java.util.Random(41)
    repeat(1000) {
        val length = random.nextInt(700)
        val value = buildString { repeat(length) { append(('a'.code + random.nextInt(26)).toChar()) } }
        val reader = object : Reader() {
            var offset = 0
            override fun read(cbuf: CharArray, off: Int, len: Int): Int {
                if (offset == value.length) return -1
                val take = minOf(len, value.length - offset, 1 + random.nextInt(13))
                value.toCharArray(cbuf, off, offset, offset + take)
                offset += take
                return take
            }
            override fun close() = Unit
        }
        check(ShizukuStatusOutput.read(reader) == if (length <= 512) value else null)
    }
    check(ShizukuStatusOutput.read(object : Reader() {
        override fun read(cbuf: CharArray, off: Int, len: Int) = 0
        override fun close() = Unit
    }) == null)
    try {
        ShizukuStatusOutput.read(object : Reader() {
            override fun read(cbuf: CharArray, off: Int, len: Int): Int = throw IOException("pipe failed")
            override fun close() = Unit
        })
        error("Exception swallowed")
    } catch (_: IOException) { }
    val worker = BoundedShizukuRead(2, 150)
    val entered = CountDownLatch(2)
    val release = CountDownLatch(1)
    val cleaning = CountDownLatch(2)
    val finish = CountDownLatch(1)
    val delayedCommands = AtomicInteger()
    try {
        val calls = List(2) { async {
            worker.read {
                try {
                    entered.countDown(); check(release.await(10, TimeUnit.SECONDS))
                    currentCoroutineContext().ensureActive()
                    delayedCommands.incrementAndGet(); true
                } finally { cleaning.countDown(); check(finish.await(10, TimeUnit.SECONDS)) }
            }
        } }
        check(withContext(Dispatchers.IO) { entered.await(5, TimeUnit.SECONDS) })
        calls.forEach { check(it.await() == null) }
        repeat(1000) { check(worker.read<Boolean> { error("occupied") } == null) }
        release.countDown()
        check(withContext(Dispatchers.IO) { cleaning.await(5, TimeUnit.SECONDS) })
        repeat(1000) { check(worker.read<Boolean> { error("cleanup pending") } == null) }
        check(delayedCommands.get() == 0)
    } finally { release.countDown(); finish.countDown() }
    withTimeout(5_000) { while (worker.read { true } != true) delay(5) }
    check(worker.read<Boolean> { null } == null)
    check(worker.read<Boolean> { throw IllegalStateException("failure") } == null)
    repeat(500) { check(worker.read { false } == false) }
    val cancelledReads = BoundedShizukuRead(1, 10_000)
    val started = CountDownLatch(1)
    val unblock = CountDownLatch(1)
    val published = AtomicInteger()
    try {
        val task = launch {
            cancelledReads.read { started.countDown(); check(unblock.await(10, TimeUnit.SECONDS)); "late" }
            published.incrementAndGet()
        }
        check(withContext(Dispatchers.IO) { started.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { task.cancelAndJoin() }
        check(cancelledReads.read<String> { error("cancelled read holds slot") } == null)
    } finally { unblock.countDown() }
    withTimeout(5_000) { while (cancelledReads.read { "ready" } != "ready") delay(5) }
    check(published.get() == 0)
    println("Shizuku status: output cap, timeout, cancellation, cleanup, 2000 busy retries and recovery checked")
    println("Synthetic JVM operations only: no Shizuku process or Android setting was changed")
}
