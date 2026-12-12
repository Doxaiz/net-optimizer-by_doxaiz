package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.CancellationException
import java.util.concurrent.Semaphore
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** A cancelled blocking system call may continue: retain its slot until the worker really exits. */
internal class BoundedSpeedWorkers(maxOutstanding: Int) {
    private val slots = Semaphore(maxOutstanding.also { require(it > 0) })

    suspend fun <T> run(onFull: () -> T, onCancel: () -> Unit, work: () -> T): T =
        suspendCancellableCoroutine { continuation ->
            if (!slots.tryAcquire()) {
                if (continuation.isActive) continuation.resume(onFull())
                return@suspendCancellableCoroutine
            }
            continuation.invokeOnCancellation {
                try { onCancel() } catch (_: Exception) { /* Best-effort abort. */ }
            }
            try {
                Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                    val outcome = try {
                        if (!continuation.isActive) throw CancellationException("Cancelled before start")
                        Result.success(work())
                    } catch (e: Throwable) {
                        Result.failure(e)
                    } finally {
                        // Release before the caller can start its next measurement.
                        slots.release()
                    }
                    if (continuation.isActive) continuation.resumeWith(outcome)
                })
            } catch (e: Exception) {
                slots.release()
                if (continuation.isActive) continuation.resumeWith(Result.failure(e))
            }
        }
}
