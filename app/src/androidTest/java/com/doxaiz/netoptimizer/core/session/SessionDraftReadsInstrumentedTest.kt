package com.doxaiz.netoptimizer.core.session

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Synthetic delayed read: not a test of real Android storage or process death. */
@RunWith(AndroidJUnit4::class)
class SessionDraftReadsInstrumentedTest {
    @Test fun timeoutRetainsSlotAndLateDraftIsNotReturned() = runBlocking {
        val reads = SessionDraftReads(1, 2_000)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val exited = CountDownLatch(1)
        val mainReads = AtomicInteger()
        try {
            val task = async { reads.read {
                try {
                    if (Thread.currentThread() === Looper.getMainLooper().thread) mainReads.incrementAndGet()
                    entered.countDown(); check(release.await(20, TimeUnit.SECONDS)); "old"
                } finally { exited.countDown() }
            } }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            assertEquals(SessionDraftReadResult.TimedOut, task.await())
            assertEquals(SessionDraftReadResult.Busy, reads.read { "new" })
        } finally { release.countDown() }
        assertTrue(withContext(Dispatchers.IO) { exited.await(10, TimeUnit.SECONDS) })
        withTimeout(10_000) { while (reads.read { "new" } != SessionDraftReadResult.Value("new")) delay(10) }
        assertEquals(0, mainReads.get())
    }
}
