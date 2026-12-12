package com.doxaiz.netoptimizer.core.net

import android.content.Context
import android.net.Network
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import java.net.HttpURLConnection
import java.net.Socket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import java.security.SecureRandom
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

/** Foreground-only, bounded transfers to Cloudflare, bound to the original cellular network. */
class SpeedTester(private val context: Context) {
    suspend fun test(mode: SpeedTestMode = SpeedTestMode.ECONOMY): SpeedResult = suspendCancellableCoroutine { continuation ->
        val cancelled = AtomicBoolean(false)
        val connection = AtomicReference<HttpURLConnection?>(null)
        val probeSocket = AtomicReference<Socket?>(null)
        continuation.invokeOnCancellation {
            cancelled.set(true)
            // Disconnect off the main thread: a vendor's socket implementation can block.
            Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                try { probeSocket.get()?.close() } catch (_: Exception) { }
                connection.get()?.disconnect()
            })
        }
        Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
            try {
                val network = CellularNetwork.active(context)
                val manager = context.getSystemService(ConnectivityManager::class.java)
                val changed = AtomicBoolean(false)
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(available: Network) {
                        if (available != network) changed.set(true)
                    }
                    override fun onLost(lost: Network) {
                        if (lost == network) changed.set(true)
                    }
                    override fun onCapabilitiesChanged(current: Network, caps: NetworkCapabilities) {
                        if (current == network &&
                            !CellularNetwork.isDirectCellular(caps)) changed.set(true)
                    }
                }
                var registered = false
                val downloadLatency = AtomicReference<LoadedLatency?>(null)
                val uploadLatency = AtomicReference<LoadedLatency?>(null)
                // A timed-out sampler must never race the next phase for the shared socket.
                val canProbe = AtomicBoolean(true)
                val result = try {
                    if (network != null && manager != null) {
                        manager.registerDefaultNetworkCallback(callback)
                        registered = true
                    }
                    SpeedTestPlan.run(
                        hasInitialNetwork = network != null && manager != null,
                        sameNetwork = { network != null && !changed.get() && CellularNetwork.active(context) == network },
                        batteryOk = { CellularNetwork.batteryOk(context) },
                        cancelled = { cancelled.get() },
                        mode = mode,
                        transfer = { direction, count, check ->
                            transfer(requireNotNull(network), direction, count, connection, probeSocket, cancelled, check,
                                if (direction == SpeedDirection.DOWNLOAD) downloadLatency else uploadLatency, canProbe)
                        }
                    )
                } finally {
                    if (registered) manager?.unregisterNetworkCallback(callback)
                }
                val completed = if (result.status == SpeedStatus.COMPLETED) result.copy(
                    downloadLatency = downloadLatency.get().takeIf { result.downloadMbps != null },
                    uploadLatency = uploadLatency.get().takeIf { result.uploadMbps != null },
                    networkHandle = network?.networkHandle,
                    completedAtElapsedMs = SystemClock.elapsedRealtime()
                ) else result
                if (continuation.isActive) continuation.resume(completed)
            } catch (e: CancellationException) {
                // An unexpected worker interruption must not leave an active caller waiting forever.
                if (continuation.isActive) continuation.cancel(e)
            } catch (e: Exception) {
                if (continuation.isActive) continuation.resumeWith(Result.failure(e))
            }
        })
    }

    private fun transfer(
        network: Network,
        direction: SpeedDirection,
        count: Int,
        current: AtomicReference<HttpURLConnection?>,
        probeSocket: AtomicReference<Socket?>,
        cancelled: AtomicBoolean,
        check: () -> Unit,
        latency: AtomicReference<LoadedLatency?>,
        canProbe: AtomicBoolean
    ): Double? {
        val probe = if (canProbe.get())
            DownloadLatencyProbe(cancelled, check, { tcpConnect(network, probeSocket, cancelled) }) else null
        probe?.measureIdle()
        val url = if (direction == SpeedDirection.DOWNLOAD)
            "https://speed.cloudflare.com/__down?bytes=$count" else "https://speed.cloudflare.com/__up"
        val conn = network.openConnection(URL(url)) as HttpURLConnection
        current.set(conn)
        try {
            check() // Also handles cancellation between openConnection and registration.
            conn.connectTimeout = 8_000
            conn.readTimeout = 8_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Cache-Control", "no-cache")
            conn.setRequestProperty("Accept-Encoding", "identity")
            if (direction == SpeedDirection.UPLOAD) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(count)
                conn.setRequestProperty("Content-Type", "application/octet-stream")
            }
            val buffer = ByteArray(16 * 1024)
            if (direction == SpeedDirection.UPLOAD) SecureRandom().nextBytes(buffer)
            val start = System.nanoTime()
            // The cooperative checks cannot run while HttpURLConnection is blocked in I/O.
            // Disconnect on a separate daemon thread at the deadline; some vendor
            // implementations may not unblock immediately, so this remains best effort.
            TransferWatchdog(MAX_TRANSFER_MILLIS) { conn.disconnect() }.use { watchdog ->
                var lastSafetyCheck = start
                fun checkDeadline() {
                    if (cancelled.get()) throw CancellationException()
                    val now = System.nanoTime()
                    if (now - lastSafetyCheck >= 250_000_000L) {
                        check()
                        lastSafetyCheck = now
                    }
                    if (now - start > MAX_TRANSFER_NANOS) throw java.io.IOException("Transfer deadline")
                }
                if (direction == SpeedDirection.DOWNLOAD) {
                    val status = conn.responseCode
                    val declared = conn.contentLengthLong
                    if (!DownloadProgress.acceptsHeaders(status, conn.contentEncoding, declared, count)) return null
                    val complete = conn.inputStream.use { input ->
                        DownloadProgress.read(input, buffer, count, declared, ::checkDeadline) { probe?.onBytes(it) }
                    }
                    if (!complete) return null
                } else {
                    conn.outputStream.use { output ->
                        UploadProgress.write(output, buffer, count, ::checkDeadline) { probe?.onBytes(it) }
                    }
                    checkDeadline()
                    if (conn.responseCode !in 200..299) return null
                }
                checkDeadline()
                // Decide atomically against the watchdog before publishing a result.
                watchdog.close()
                if (watchdog.expired) throw java.io.IOException("Transfer deadline")
                return SpeedTestPlan.mbps(count.toLong(), System.nanoTime() - start)
            }
        } finally {
            try {
                probe?.let {
                    try { latency.set(it.finish()) } finally {
                        if (it.samplerRunning()) canProbe.set(false)
                    }
                }
            } finally {
                current.compareAndSet(conn, null)
                conn.disconnect()
            }
        }
    }

    private fun tcpConnect(network: Network, current: AtomicReference<Socket?>, cancelled: AtomicBoolean): Int {
        val socket = Socket()
        current.set(socket)
        return try {
            if (cancelled.get()) throw CancellationException()
            network.bindSocket(socket)
            val target = InetAddress.getByAddress(byteArrayOf(1, 1, 1, 1))
            val start = System.nanoTime()
            socket.connect(InetSocketAddress(target, 443), 1_500)
            ((System.nanoTime() - start) / 1_000_000).toInt()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            -1
        } finally {
            current.compareAndSet(socket, null)
            try { socket.close() } catch (_: Exception) { }
        }
    }

    companion object {
        private const val MAX_TRANSFER_MILLIS = 45_000L
        private const val MAX_TRANSFER_NANOS = MAX_TRANSFER_MILLIS * 1_000_000L
    }
}
