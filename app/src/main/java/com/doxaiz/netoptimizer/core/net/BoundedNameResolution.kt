package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.CancellationException
import java.util.concurrent.Semaphore
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** The system resolver can outlive a cancelled caller; cap those outstanding calls. */
internal class BoundedNameResolution(maxOutstanding: Int) {
    private val slots: Semaphore

    init {
        require(maxOutstanding > 0)
        slots = Semaphore(maxOutstanding)
    }

    suspend fun <T : Any> resolve(lookup: () -> T?): T? {
        currentCoroutineContext().ensureActive()
        if (!slots.tryAcquire()) return null
        return suspendCancellableCoroutine { continuation ->
            try {
                Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                    try {
                        if (!continuation.isActive) return@Runnable
                        val result = lookup()
                        if (continuation.isActive) continuation.resume(result)
                    } catch (e: CancellationException) {
                        if (continuation.isActive) continuation.cancel(e)
                    } catch (_: Exception) {
                        if (continuation.isActive) continuation.resume(null)
                    } finally {
                        // Even if the caller has left, keep the slot until the blocking
                        // system call actually returns. Cancellation cannot stop it.
                        slots.release()
                    }
                })
            } catch (_: Exception) {
                slots.release()
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }
}

/** Shared across screens and target batches; no queue of background DNS lookups. */
internal object NetworkNameResolution {
    private val resolver = BoundedNameResolution(16)
    suspend fun <T : Any> resolve(lookup: () -> T?): T? = resolver.resolve(lookup)
}
