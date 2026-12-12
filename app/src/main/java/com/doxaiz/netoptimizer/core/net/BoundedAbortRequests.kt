package com.doxaiz.netoptimizer.core.net

import kotlinx.coroutines.Dispatchers
import java.util.concurrent.Semaphore
import kotlin.coroutines.EmptyCoroutineContext

/** Vendor close/disconnect can itself block. Refuse excess aborts rather than queue them indefinitely. */
internal class BoundedAbortRequests(maxOutstanding: Int) {
    private val slots = Semaphore(maxOutstanding.also { require(it > 0) })

    fun schedule(abort: () -> Unit): Boolean {
        if (!slots.tryAcquire()) return false
        return try {
            Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                try { abort() } catch (_: Exception) { /* Abort is best effort. */ }
                finally { slots.release() }
            })
            true
        } catch (_: Exception) {
            slots.release()
            false
        }
    }
}
