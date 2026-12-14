package com.doxaiz.netoptimizer.core.session

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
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

/** Synthetic callback lifecycle; does not register real Android network callbacks. */
@RunWith(AndroidJUnit4::class)
class SessionRegistrationInstrumentedTest {
    @Test fun canceledSetupKeepsSlotUntilBlockedCleanupFinishes() = runBlocking {
        val runner = SessionRegistrationRunner(1)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val cleaned = CountDownLatch(1)
        val mainThreadWork = AtomicInteger()
        val handle = runner.start<String> { ready ->
            try {
                if (Thread.currentThread() === Looper.getMainLooper().thread) mainThreadWork.incrementAndGet()
                ready("mobile")
                awaitCancellation()
            } finally {
                entered.countDown()
                try { check(release.await(20, TimeUnit.SECONDS)) } finally { cleaned.countDown() }
            }
        }!!
        try {
            assertEquals(SessionRegistrationResult.Ready("mobile"), handle.awaitReady(10_000))
            handle.close()
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            assertNull(runner.start<String> { error("slot still occupied") })
        } finally { handle.close(); release.countDown() }
        assertTrue(withContext(Dispatchers.IO) { cleaned.await(10, TimeUnit.SECONDS) })
        withTimeout(10_000) {
            var next = runner.start<String> { ready -> ready("next"); awaitCancellation() }
            while (next == null) { delay(10); next = runner.start { ready -> ready("next"); awaitCancellation() } }
            assertEquals(SessionRegistrationResult.Ready("next"), next.awaitReady(10_000))
            next.close()
        }
        assertEquals(0, mainThreadWork.get())
    }
}
