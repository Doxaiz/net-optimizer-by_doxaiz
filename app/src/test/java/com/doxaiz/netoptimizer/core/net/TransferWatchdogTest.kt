package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class TransferWatchdogTest {
    @Test fun abortsAStillBlockedTransfer() {
        val called = CountDownLatch(1)
        TransferWatchdog(30) { called.countDown() }.use {
            assertTrue("abort was not called", called.await(5, TimeUnit.SECONDS))
            assertTrue(it.expired)
        }
    }

    @Test fun completedTransferDoesNotGetAbortedLater() {
        val called = CountDownLatch(1)
        val watchdog = TransferWatchdog(150) { called.countDown() }
        watchdog.close()
        assertFalse("completed transfer was aborted", called.await(400, TimeUnit.MILLISECONDS))
        assertFalse(watchdog.expired)
    }

    @Test fun disarmingDoesNotWaitForABlockedAbort() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val watchdog = TransferWatchdog(30) {
            entered.countDown()
            release.await(5, TimeUnit.SECONDS)
        }
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            Thread { watchdog.close(); closed.countDown() }.start()
            assertTrue("close waited for blocked abort", closed.await(2, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            watchdog.close()
        }
    }

    @Test fun rejectsNonPositiveTimeout() {
        assertThrows(IllegalArgumentException::class.java) { TransferWatchdog(0) {} }
    }
}
