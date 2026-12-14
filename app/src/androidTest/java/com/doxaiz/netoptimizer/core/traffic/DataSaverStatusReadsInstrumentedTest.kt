package com.doxaiz.netoptimizer.core.traffic

import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** A deliberately stalled synthetic query, not a real change to the Android setting. */
@RunWith(AndroidJUnit4::class)
class DataSaverStatusReadsInstrumentedTest {
    @Test fun blockedReadDoesNotOccupyMainAndSlotRemainsBusyAfterTimeout() = runBlocking {
        val reads = DataSaverStatusReads(1, 2_000)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val finished = CountDownLatch(1)
        val mainThread = AtomicBoolean(false)
        try {
            val old = async { reads.read {
                try {
                    mainThread.set(Thread.currentThread() === Looper.getMainLooper().thread)
                    entered.countDown()
                    check(release.await(20, TimeUnit.SECONDS))
                    DataSaverStatus.OFF
                } finally { finished.countDown() }
            } }
            assertTrue(withContext(Dispatchers.IO) { entered.await(10, TimeUnit.SECONDS) })
            assertEquals(DataSaverStatus.UNKNOWN, old.await())
            assertEquals(DataSaverStatus.UNKNOWN, reads.read { error("busy query must not run") })
        } finally { release.countDown() }
        assertTrue(withContext(Dispatchers.IO) { finished.await(10, TimeUnit.SECONDS) })
        withTimeout(10_000) { while (reads.read { DataSaverStatus.ON } != DataSaverStatus.ON) delay(10) }
        assertEquals(false, mainThread.get())
    }
}
