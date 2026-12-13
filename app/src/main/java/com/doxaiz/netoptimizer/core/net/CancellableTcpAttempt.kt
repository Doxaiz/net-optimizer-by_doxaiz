package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CancellationException
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** Capacity exhaustion is not a failed TCP response and must not become a loss statistic. */
internal class TcpCapacityException : Exception("TCP attempts are still finishing")

/** Retains a slot until even a cancelled vendor bind/connect/close call actually returns. */
internal class TcpAttemptRunner(maxOutstanding: Int, private val aborts: BoundedAbortRequests) {
    private val slots = Semaphore(maxOutstanding.also { require(it > 0) })

    suspend fun measure(
        destination: InetSocketAddress,
        timeoutMs: Int = 2_500,
        createSocket: () -> Socket = { Socket() },
        bind: (Socket) -> Unit
    ): Int {
        require(timeoutMs > 0)
        currentCoroutineContext().ensureActive()
        if (!slots.tryAcquire()) throw TcpCapacityException()
        return suspendCancellableCoroutine { continuation ->
            val cancelled = AtomicBoolean(false)
            val socket = AtomicReference<Socket?>(null)
            continuation.invokeOnCancellation {
                cancelled.set(true)
                socket.get()?.let { active ->
                    // Some vendor close implementations can hang too; never queue them unboundedly.
                    aborts.schedule { active.close() }
                }
            }
            try {
                Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                    var owned: Socket? = null
                    try {
                        if (cancelled.get()) return@Runnable
                        owned = createSocket()
                        socket.set(owned)
                        if (cancelled.get()) return@Runnable
                        bind(owned)
                        if (cancelled.get()) return@Runnable
                        val start = System.nanoTime()
                        owned.connect(destination, timeoutMs)
                        val elapsedMs = (System.nanoTime() - start) / 1_000_000
                        val result = elapsedMs.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt() ?: -1
                        if (continuation.isActive) continuation.resume(result)
                    } catch (e: CancellationException) {
                        if (continuation.isActive) continuation.cancel(e)
                    } catch (_: Exception) {
                        if (continuation.isActive) continuation.resume(-1)
                    } finally {
                        socket.compareAndSet(owned, null)
                        try { owned?.close() } catch (_: Exception) { }
                        finally { slots.release() }
                    }
                })
            } catch (e: Exception) {
                slots.release()
                if (continuation.isActive) continuation.resumeWith(Result.failure(e))
            }
        }
    }
}

/** Shared across all targets and screens, including workers left behind by cancellation. */
internal object CancellableTcpAttempt {
    private val runner = TcpAttemptRunner(16, BoundedAbortRequests(16))
    suspend fun measure(
        destination: InetSocketAddress,
        timeoutMs: Int = 2_500,
        createSocket: () -> Socket = { Socket() },
        bind: (Socket) -> Unit
    ): Int = runner.measure(destination, timeoutMs, createSocket, bind)
}
