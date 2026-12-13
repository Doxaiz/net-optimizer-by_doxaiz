package com.doxaiz.netoptimizer.core.dns

import com.doxaiz.netoptimizer.core.net.BoundedAbortRequests
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.CancellationException
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** Capacity exhaustion is distinct from a DNS timeout or malformed response. */
internal class DnsCapacityException : Exception("DNS attempts are still finishing")

/** Slots remain occupied until blocked vendor I/O and cleanup actually return. */
internal class DnsAttemptRunner(maxOutstanding: Int, private val aborts: BoundedAbortRequests) {
    private val slots = Semaphore(maxOutstanding.also { require(it > 0) })
    suspend fun measure(
        destination: InetSocketAddress,
        timeoutMs: Int = 1_500,
        createSocket: () -> DatagramSocket = { DatagramSocket() },
        bind: (DatagramSocket) -> Unit
    ): Int {
        require(timeoutMs > 0)
        currentCoroutineContext().ensureActive()
        if (!slots.tryAcquire()) throw DnsCapacityException()
        return suspendCancellableCoroutine { continuation ->
            val cancelled = AtomicBoolean(false)
            val socket = AtomicReference<DatagramSocket?>(null)
            continuation.invokeOnCancellation {
                cancelled.set(true)
                // Vendor close may block too; never block the caller or enqueue without bound.
                socket.get()?.let { active -> aborts.schedule { active.close() } }
            }
            try {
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

internal object CancellableDnsAttempt {
    private val runner = DnsAttemptRunner(16, BoundedAbortRequests(16))
    suspend fun measure(
        destination: InetSocketAddress,
        timeoutMs: Int = 1_500,
        createSocket: () -> DatagramSocket = { DatagramSocket() },
        bind: (DatagramSocket) -> Unit
    ): Int = runner.measure(destination, timeoutMs, createSocket, bind)
}
