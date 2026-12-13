package com.doxaiz.netoptimizer.core.traffic

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicReference

/** Cancelled binder calls may keep running; a slot is held until the worker really finishes. */
internal class BoundedTrafficQueries(maxOutstanding: Int) {
    private val slots = Semaphore(maxOutstanding.also { require(it > 0) })

    suspend fun <T> run(onFull: () -> T, work: suspend () -> T): T {
        currentCoroutineContext().ensureActive()
        if (!slots.tryAcquire()) return onFull()
        return suspendCancellableCoroutine { continuation ->
            val outcome = AtomicReference<Result<T>?>(null)
            val worker = try {
                CoroutineScope(Dispatchers.IO).launch(start = CoroutineStart.LAZY) {
                    outcome.set(runCatching { work() })
                }
            } catch (e: Throwable) {
                slots.release()
                if (continuation.isActive) continuation.resumeWith(Result.failure(e))
                return@suspendCancellableCoroutine
            }
            // Completion also runs if a lazy worker is cancelled before it starts.
            worker.invokeOnCompletion { cause ->
                slots.release()
                if (continuation.isActive) {
                    val result = outcome.get()
                    val error = result?.exceptionOrNull() ?: cause
                    when {
                        error is CancellationException -> continuation.cancel(error)
                        error != null -> continuation.resumeWith(Result.failure(error))
                        result != null -> continuation.resumeWith(result)
                        else -> continuation.resumeWith(Result.failure(IllegalStateException("Traffic query ended without a result")))
                    }
                }
            }
            continuation.invokeOnCancellation { worker.cancel() }
            worker.start()
        }
    }
}
