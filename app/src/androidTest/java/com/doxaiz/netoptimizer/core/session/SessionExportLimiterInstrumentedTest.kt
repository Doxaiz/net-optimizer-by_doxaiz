package com.doxaiz.netoptimizer.core.session

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.data.SessionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class SessionExportLimiterInstrumentedTest {
    @Test fun timeoutDoesNotFreeBlockedWriteOrItsCleanup() = runBlocking {
        val limiter = SessionExportLimiter(2_000)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val cleaning = CountDownLatch(1)
        val releaseCleanup = CountDownLatch(1)
        val published = AtomicInteger()
        try {
            val result = async {
                limiter.export {
                    try {
                        started.countDown()
                        check(release.await(20, TimeUnit.SECONDS))
                        currentCoroutineContext().ensureActive()
                        published.incrementAndGet()
                        1
                    } finally {
                        cleaning.countDown()
                        check(releaseCleanup.await(20, TimeUnit.SECONDS))
                    }
                }
            }
            assertTrue(withContext(Dispatchers.IO) { started.await(10, TimeUnit.SECONDS) })
            assertEquals(SessionExportResult.TimedOut, result.await())
            repeat(50) { assertEquals(SessionExportResult.Busy, limiter.export { fail("Started blocked write"); 0 }) }
            release.countDown()
            assertTrue(withContext(Dispatchers.IO) { cleaning.await(10, TimeUnit.SECONDS) })
            repeat(50) { assertEquals(SessionExportResult.Busy, limiter.export { fail("Started during cleanup"); 0 }) }
            assertEquals(0, published.get())
        } finally { release.countDown(); releaseCleanup.countDown() }
        withTimeout(10_000) { while (limiter.export { 2 } != SessionExportResult.Saved(2)) delay(10) }
        assertEquals(0, published.get())
    }
    @Test fun cancelledOpenIsClosedWithoutWritingCsv() = runBlocking {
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
                opened.countDown(); check(release.await(20, TimeUnit.SECONDS)); stream
            } }
            fail("Cancelled operation reported success")
        }
        try {
            assertTrue(withContext(Dispatchers.IO) { opened.await(10, TimeUnit.SECONDS) })
            withTimeout(5_000) { job.cancelAndJoin() }
            assertEquals(SessionExportResult.Busy, limiter.export { fail("Blocked open must hold slot"); 0 })
        } finally { release.countDown() }
        assertTrue(withContext(Dispatchers.IO) { closed.await(10, TimeUnit.SECONDS) })
        assertEquals(0, stream.size())
        withTimeout(10_000) { while (limiter.export { 1 } != SessionExportResult.Saved(1)) delay(10) }
    }

    @Test fun successfulWriterClosesProviderExactlyOnce() = runBlocking {
        val row = SessionEntity(-2, "Тест", 0, "Игра", 1, 30, 40, 0, -1.0, 0, -90, "B3", "DNS", "Оператор", "30", false)
        val closes = AtomicInteger()
        val stream = object : ByteArrayOutputStream() {
            override fun close() { check(closes.incrementAndGet() == 1); super.close() }
        }
        assertEquals(1, SessionExportWriter.write(listOf(row)) { stream })
        assertEquals(1, closes.get())
        assertTrue(stream.toString("UTF-8").contains("Тест"))
    }

}
