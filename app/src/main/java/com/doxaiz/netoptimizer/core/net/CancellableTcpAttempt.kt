package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** One TCP connect; cancellation closes its socket without blocking the caller's thread. */
internal object CancellableTcpAttempt {
    suspend fun measure(
        destination: InetSocketAddress,
        timeoutMs: Int = 2_500,
        createSocket: () -> Socket = { Socket() },
        bind: (Socket) -> Unit
    ): Int {
        require(timeoutMs > 0)
        return suspendCancellableCoroutine { continuation ->
            val cancelled = AtomicBoolean(false)
            val socket = AtomicReference<Socket?>(null)
            continuation.invokeOnCancellation {
                cancelled.set(true)
                val active = socket.get()
                if (active != null) Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                    try { active.close() } catch (_: Exception) { }
                })
            }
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
                }
            })
        }
    }
}
