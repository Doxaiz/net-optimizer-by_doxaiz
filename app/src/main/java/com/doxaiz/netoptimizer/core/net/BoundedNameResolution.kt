package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CancellationException
import java.util.concurrent.Semaphore
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** The system resolver is at its process-wide limit; no lookup was started. */
internal class NameResolutionCapacityException : Exception("Address lookups are still finishing")

/** The system resolver can outlive a cancelled caller; cap those outstanding calls. */
internal class BoundedNameResolution(maxOutstanding: Int) {
    private val slots: Semaphore

    init {
        require(maxOutstanding > 0)
        slots = Semaphore(maxOutstanding)
    }

    suspend fun <T : Any> resolveWithin(timeoutMs: Long, lookup: () -> T?): T? {
        require(timeoutMs > 0)
        return withTimeoutOrNull(timeoutMs) { resolve(lookup) }
    }

    suspend fun <T : Any> resolveWithinOrThrowWhenBusy(timeoutMs: Long, lookup: () -> T?): T? {
        require(timeoutMs > 0)
        return withTimeoutOrNull(timeoutMs) { resolveInternal(true, lookup) }
    }

    suspend fun <T : Any> resolve(lookup: () -> T?): T? = resolveInternal(false, lookup)

    private suspend fun <T : Any> resolveInternal(throwWhenBusy: Boolean, lookup: () -> T?): T? {
        currentCoroutineContext().ensureActive()
        if (!slots.tryAcquire()) {
            if (throwWhenBusy) throw NameResolutionCapacityException()
            return null
        }
        return suspendCancellableCoroutine { continuation ->
            try {
                Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                    var cancelled: CancellationException? = null
                    val result = try {
                        if (!continuation.isActive) return@Runnable
                        lookup()
                    } catch (e: CancellationException) {
                        cancelled = e
                        null
                    } catch (_: Exception) {
                        null
                    } finally {
                        // Keep the slot until the system call returns, but release it
                        // before waking the caller so its next lookup can reuse it.
                        slots.release()
                    }
                    if (continuation.isActive) {
                        val error = cancelled
                        if (error != null) continuation.cancel(error) else continuation.resume(result)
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
    private const val LOOKUP_TIMEOUT_MS = 10_000L
    suspend fun <T : Any> resolve(lookup: () -> T?): T? = resolver.resolveWithin(LOOKUP_TIMEOUT_MS, lookup)
    suspend fun <T : Any> resolveOrThrowWhenBusy(lookup: () -> T?): T? =
        resolver.resolveWithinOrThrowWhenBusy(LOOKUP_TIMEOUT_MS, lookup)
}
