package com.doxaiz.netoptimizer.core.session

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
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
}
