package com.doxaiz.netoptimizer.core.net

import java.util.concurrent.Semaphore

/** A timed-out sampler can outlive its speed-test worker. Never queue unlimited daemon threads. */
internal class LatencySamplerSlots(maxOutstanding: Int) {
    private val slots = Semaphore(maxOutstanding.also { require(it > 0) })

    fun start(work: () -> Unit): Thread? {
        if (!slots.tryAcquire()) return null
        try {
            return Thread({
                try { work() } finally { slots.release() }
            }, "download-latency-probe").apply { isDaemon = true; start() }
        } catch (e: Throwable) {
            slots.release()
            throw e
        }
    }
}

internal object SharedLatencySamplerSlots {
    val instance = LatencySamplerSlots(2)
}
