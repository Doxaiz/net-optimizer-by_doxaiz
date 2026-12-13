package com.doxaiz.netoptimizer.core.shizuku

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
import java.io.StringReader
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Synthetic workers and text only: does not invoke Shizuku or change settings. */
@RunWith(AndroidJUnit4::class)
class BoundedShizukuReadInstrumentedTest {
    @Test fun blockedStatusChecksAreUnknownAndSlotsRemainHeldThroughCleanup() = runBlocking {
        val reads = BoundedShizukuRead(2, 2_000)
        val entered = CountDownLatch(2)
        val release = CountDownLatch(1)
        val cleaning = CountDownLatch(2)
        val finish = CountDownLatch(1)
        val commands = AtomicInteger()
        try {
            val tasks = List(2) { async {
                reads.read {
                    try {
                        entered.countDown(); check(release.await(20, TimeUnit.SECONDS))
                        currentCoroutineContext().ensureActive(); commands.incrementAndGet(); true
                    } finally { cleaning.countDown(); check(finish.await(20, TimeUnit.SECONDS)) }
                }
            } }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            tasks.forEach { assertNull(it.await()) }
            repeat(50) { assertNull(reads.read<Boolean> { fail("unexpected read"); true }) }
            release.countDown()
            assertTrue(withContext(Dispatchers.IO) { cleaning.await(10, TimeUnit.SECONDS) })
            assertNull(reads.read<Boolean> { fail("cleanup still pending"); true })
            assertEquals(0, commands.get())
        } finally { release.countDown(); finish.countDown() }
        withTimeout(10_000) { while (reads.read { true } != true) delay(10) }
    }

    @Test fun excessiveStatusOutputIsNeverAccepted() {
        assertEquals("Restrict background status: disabled\n", ShizukuStatusOutput.read(StringReader("Restrict background status: disabled\n")))
        assertNull(ShizukuStatusOutput.read(StringReader("x".repeat(513))))
    }
}
