package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.data.SessionEntity
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

fun main() = runBlocking {
    val row = SessionEntity(-2, "Тест", 0, "Игра", 1, 30, 40, 0, -1.0, 0, -90, "B3", "DNS", "Оператор", "30", false)
    val opened = CountDownLatch(1)
    val release = CountDownLatch(1)
    val closed = CountDownLatch(1)
    val stream = object : ByteArrayOutputStream() {
        override fun close() { super.close(); closed.countDown() }
    }
    val limiter = SessionExportLimiter(10_000)
    val job = launch {
        limiter.export { SessionExportWriter.write(listOf(row)) {
            opened.countDown()
            check(release.await(10, TimeUnit.SECONDS))
            stream
        } }
        error("Cancelled output reported success")
    }
    try {
        check(withContext(Dispatchers.IO) { opened.await(5, TimeUnit.SECONDS) })
        withTimeout(2_000) { job.cancelAndJoin() }
        check(limiter.export { error("Opening provider is still blocked") } == SessionExportResult.Busy)
    } finally { release.countDown() }
    check(withContext(Dispatchers.IO) { closed.await(5, TimeUnit.SECONDS) })
    check(stream.size() == 0) // No BOM or rows after cancelled open.
    withTimeout(5_000) { while (limiter.export { 1 } != SessionExportResult.Saved(1)) delay(5) }
    val good = ByteArrayOutputStream()
    check(SessionExportWriter.write(listOf(row)) { good } == 1)
    check(good.toString("UTF-8").contains("Тест"))
    try { SessionExportWriter.write(listOf(row)) { null }; error("Null output accepted") }
    catch (_: IOException) { }
    val accessed = AtomicBoolean(false)
    try { SessionExportWriter.write(emptyList()) { accessed.set(true); good }; error("Empty input accepted") }
    catch (_: IllegalArgumentException) { }
    check(!accessed.get())
    println("Session export writer: cancelled blocked open closes without bytes; normal output and errors checked")
}
