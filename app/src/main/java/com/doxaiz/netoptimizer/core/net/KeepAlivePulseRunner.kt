package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.DatagramSocket
import java.util.concurrent.CancellationException
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** A cancelled vendor call may not return: retain capacity through socket cleanup. */
internal class KeepAlivePulseRunner(maxOutstanding: Int, private val aborts: BoundedAbortRequests) {
    private val slots = Semaphore(maxOutstanding.also { require(it > 0) })

    suspend fun send(
        createSocket: () -> DatagramSocket = { DatagramSocket() },
        interruption: () -> KeepAliveStatus?,
        bind: (DatagramSocket) -> Unit,
        send: (DatagramSocket) -> Unit
    ): KeepAliveStatus {
        currentCoroutineContext().ensureActive()
        if (!slots.tryAcquire()) return KeepAliveStatus.BUSY
        return suspendCancellableCoroutine { continuation ->
            val cancelled = AtomicBoolean(false)
            val socket = AtomicReference<DatagramSocket?>(null)
            continuation.invokeOnCancellation {
                cancelled.set(true)
                socket.get()?.let { active -> aborts.schedule { active.close() } }
            }
            try {
                Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                    var owned: DatagramSocket? = null
                    var cancelledByWorker: CancellationException? = null
                    val result = try {
                        if (cancelled.get()) return@Runnable
                        owned = createSocket()
                        socket.set(owned)
                        if (cancelled.get()) return@Runnable
                        val before = interruption()
                        if (before != null) before else {
                            if (cancelled.get()) return@Runnable
                            bind(owned)
                            if (cancelled.get()) return@Runnable
                            val afterBind = interruption()
                            if (afterBind != null) afterBind else {
                                if (cancelled.get()) return@Runnable
                                send(owned)
                                interruption() ?: KeepAliveStatus.SENT
                            }
                        }
                    } catch (e: CancellationException) {
                        cancelledByWorker = e
                        KeepAliveStatus.SEND_FAILED
                    } catch (_: Exception) {
                        KeepAliveStatus.SEND_FAILED
                    } finally {
                        socket.compareAndSet(owned, null)
                        try { owned?.close() } catch (_: Exception) { }
                        finally { slots.release() }
                    }
                    if (continuation.isActive) {
                        val error = cancelledByWorker
                        if (error != null) continuation.cancel(error) else continuation.resume(result)
                    }
                })
            } catch (e: Exception) {
                slots.release()
                if (continuation.isActive) continuation.resumeWith(Result.failure(e))
            }
        }
    }
}

internal object SharedKeepAlivePulse {
    val runner = KeepAlivePulseRunner(2, BoundedAbortRequests(2))
}
