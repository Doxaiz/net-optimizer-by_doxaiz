package com.doxaiz.netoptimizer.core.session

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Semaphore

internal sealed interface SessionRegistrationResult<out T> {
    data class Ready<T>(val value: T) : SessionRegistrationResult<T>
    data object Failed : SessionRegistrationResult<Nothing>
    data object TimedOut : SessionRegistrationResult<Nothing>
}

/** One slot covers setup, the active registration, and actual callback cleanup. */
internal class SessionRegistrationRunner(maxOutstanding: Int) {
    private val slots = Semaphore(maxOutstanding.also { require(it > 0) })
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    internal class Handle<T>(private val worker: Job, private val ready: CompletableDeferred<SessionRegistrationResult<T>>) {
        suspend fun awaitReady(timeoutMs: Long): SessionRegistrationResult<T> {
            require(timeoutMs > 0)
            return withTimeoutOrNull(timeoutMs) { ready.await() } ?: SessionRegistrationResult.TimedOut
        }
        fun close() { worker.cancel() }
    }

    fun <T> start(work: suspend ((T) -> Unit) -> Unit): Handle<T>? {
        if (!slots.tryAcquire()) return null
        val ready = CompletableDeferred<SessionRegistrationResult<T>>()
        val worker = try {
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    work { value -> ready.complete(SessionRegistrationResult.Ready(value)) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    ready.complete(SessionRegistrationResult.Failed)
                } finally {
                    ready.complete(SessionRegistrationResult.Failed)
                }
            }
        } catch (e: Throwable) {
            slots.release()
            throw e
        }
        worker.invokeOnCompletion { slots.release() }
        val handle = Handle(worker, ready)
        worker.start()
        return handle
    }
}

internal object SessionRegistrations {
    const val START_TIMEOUT_MS = 15_000L
    val runner = SessionRegistrationRunner(maxOutstanding = 2)
}
