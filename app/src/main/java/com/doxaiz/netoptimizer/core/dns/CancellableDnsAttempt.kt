package com.doxaiz.netoptimizer.core.dns

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** Runs blocking UDP I/O off the caller thread and closes the socket on cancellation. */
internal object CancellableDnsAttempt {
    suspend fun measure(
        destination: InetSocketAddress,
        timeoutMs: Int = 1_500,
        createSocket: () -> DatagramSocket = { DatagramSocket() },
        bind: (DatagramSocket) -> Unit
    ): Int {
        require(timeoutMs > 0)
        return suspendCancellableCoroutine { continuation ->
            val cancelled = AtomicBoolean(false)
            val socket = AtomicReference<DatagramSocket?>(null)
            continuation.invokeOnCancellation {
                cancelled.set(true)
                // DatagramSocket.close is intended to unblock a thread in receive().
                try { socket.get()?.close() } catch (_: Exception) { }
            }
            Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                var owned: DatagramSocket? = null
                try {
                    if (cancelled.get()) return@Runnable
                    owned = createSocket()
                    socket.set(owned)
                    if (cancelled.get()) return@Runnable
                    bind(owned)
                    if (cancelled.get()) return@Runnable
                    val result = DnsUdpProbe.measure(owned, destination, timeoutMs)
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
