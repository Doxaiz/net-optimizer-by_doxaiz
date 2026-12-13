package com.doxaiz.netoptimizer.ui.home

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

/** Exercises scheduling with synthetic reads, not real device settings. */
@RunWith(AndroidJUnit4::class)
class ConnectionReadinessInstrumentedTest {
    @Test fun timeoutKeepsSlotAndDoesNotRunReadOnMain() = runBlocking {
        val queries = ConnectionReadinessQueries(1, 2_000)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val exited = CountDownLatch(1)
        val mainThreadReads = AtomicInteger()
        val expected = ConnectionReadiness(true, false, null)
        try {
            val task = async {
                queries.read {
                    try {
                        if (Thread.currentThread() === Looper.getMainLooper().thread) mainThreadReads.incrementAndGet()
                        entered.countDown(); check(release.await(20, TimeUnit.SECONDS)); expected
                    } finally { exited.countDown() }
                }
            }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            assertNull(task.await())
            assertNull(queries.read { error("busy read must not run") })
        } finally { release.countDown() }
        assertTrue(withContext(Dispatchers.IO) { exited.await(10, TimeUnit.SECONDS) })
        withTimeout(10_000) { while (queries.read { expected } != expected) delay(10) }
        assertEquals(0, mainThreadReads.get())
    }
}
