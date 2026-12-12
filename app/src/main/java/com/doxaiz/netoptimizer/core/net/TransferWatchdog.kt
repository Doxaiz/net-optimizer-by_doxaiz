package com.doxaiz.netoptimizer.core.net

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Best-effort abort of an I/O call that cannot reach the normal deadline check. */
internal class TransferWatchdog(timeoutMs: Long, abort: () -> Unit) : AutoCloseable {
    private val finished = CountDownLatch(1)
    private val lock = Any()
    private var disarmed = false
    @Volatile var expired: Boolean = false
        private set

    init {
        require(timeoutMs > 0)
        Thread({
            try {
                if (!finished.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                    val shouldAbort = synchronized(lock) {
                        if (disarmed) false else {
                            expired = true
                            disarmed = true
                            true
                        }
                    }
                    if (shouldAbort) try { abort() } catch (_: Exception) { /* Best effort. */ }
                }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }, "speed-transfer-watchdog").apply {
            // Some vendor disconnect implementations may themselves block; never hold app shutdown.
            isDaemon = true
            start()
        }
    }

    /** Disarm without waiting for an abort that has already started. */
    override fun close() {
        synchronized(lock) { disarmed = true }
        finished.countDown()
    }
}
