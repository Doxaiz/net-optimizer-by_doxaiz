package com.doxaiz.netoptimizer.core.net

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** Hermetic I/O smoke test: loopback only, no Android APIs, no public endpoint. */
fun main() {
    val executor = Executors.newFixedThreadPool(2)
    val receivedUpload = AtomicInteger()
    val releaseStalledBody = CountDownLatch(1)
    val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
    fun send(exchange: HttpExchange, count: Int, fixed: Boolean = false) {
        exchange.sendResponseHeaders(200, if (fixed) count.toLong() else 0)
        exchange.responseBody.use { output ->
            val block = ByteArray(16_384) { 0x42 }
            var left = count
            while (left > 0) {
                val n = minOf(left, block.size)
                output.write(block, 0, n)
                left -= n
            }
        }
    }
    server.createContext("/download") { exchange ->
        try {
            val requested = exchange.requestURI.rawQuery.toInt()
            send(exchange, requested)
        } finally { exchange.close() }
    }
    server.createContext("/fixed") { exchange ->
        try { send(exchange, exchange.requestURI.rawQuery.toInt(), fixed = true) } finally { exchange.close() }
    }
    server.createContext("/redirect") { exchange ->
        try {
            exchange.responseHeaders.add("Location", "/download?1000")
            exchange.sendResponseHeaders(302, -1)
        } finally { exchange.close() }
    }
    server.createContext("/encoded") { exchange ->
        try {
            exchange.responseHeaders.add("Content-Encoding", "gzip")
            exchange.sendResponseHeaders(200, -1)
        } finally { exchange.close() }
    }
    server.createContext("/stall") { exchange ->
        try {
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.write(0x42)
            exchange.responseBody.flush()
            releaseStalledBody.await(5, TimeUnit.SECONDS)
            exchange.responseBody.write(0x43)
        } catch (_: java.io.IOException) {
            // A watchdog disconnect can close the connection while the server is writing.
        } finally { exchange.close() }
    }
    server.createContext("/upload") { exchange ->
        try {
            var total = 0
            exchange.requestBody.use { input ->
                val buffer = ByteArray(16_384)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                }
            }
            receivedUpload.set(total)
            exchange.sendResponseHeaders(204, -1)
        } finally { exchange.close() }
    }
    server.executor = executor
    server.start()
    val port = server.address.port
    fun connection(path: String): HttpURLConnection = (URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection).apply {
        connectTimeout = 5_000
        readTimeout = 5_000
        instanceFollowRedirects = false
    }
    fun download(bodySize: Int, expectedSize: Int, fixed: Boolean = false,
                 checkTransfer: () -> Unit = {}, onProgress: (Int) -> Unit = {}): Boolean {
        val conn = connection("/${if (fixed) "fixed" else "download"}?$bodySize")
        return try {
            check(DownloadProgress.acceptsHeaders(conn.responseCode, conn.contentEncoding, conn.contentLengthLong, expectedSize))
            var progress = 0
            val complete = conn.inputStream.use { input ->
                DownloadProgress.read(input, ByteArray(16_384), expectedSize, conn.contentLengthLong, checkTransfer, {
                    progress += it
                    onProgress(it)
                })
            }
            check(progress == minOf(bodySize, expectedSize))
            complete
        } finally { conn.disconnect() }
    }
    fun upload(count: Int, checkTransfer: () -> Unit = {}, onProgress: (Int) -> Unit = {}) {
        receivedUpload.set(-1)
        val conn = connection("/upload")
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(count)
            var progress = 0
            conn.outputStream.use { UploadProgress.write(it, ByteArray(16_384), count, checkTransfer, { n ->
                progress += n
                onProgress(n)
            }) }
            check(conn.responseCode == 204)
            check(progress == count && receivedUpload.get() == count)
        } finally { conn.disconnect() }
    }
    try {
        for (mode in SpeedTestMode.entries) {
            val seen = mutableListOf<Pair<SpeedDirection, Int>>()
            val result = SpeedTestPlan.run(true, { true }, { true }, { false }, mode) { direction, count, check ->
                check()
                seen += direction to count
                when (direction) {
                    SpeedDirection.DOWNLOAD -> check(download(count, count))
                    SpeedDirection.UPLOAD -> upload(count)
                }
                1.0
            }
            check(result.mode == mode && result.status == SpeedStatus.COMPLETED)
            check(seen == listOf(SpeedDirection.DOWNLOAD to mode.downloadBytes, SpeedDirection.UPLOAD to mode.uploadBytes))
            println("${mode.name}: downloaded ${mode.downloadBytes}, uploaded ${mode.uploadBytes} bytes over loopback")
        }
        check(download(1_000, 1_000, fixed = true))
        check(!download(999, 1_000))
        check(!download(1_001, 1_000))
        for (path in listOf("/redirect", "/encoded")) {
            val conn = connection(path)
            try {
                check(!DownloadProgress.acceptsHeaders(conn.responseCode, conn.contentEncoding, conn.contentLengthLong, 1_000))
            } finally { conn.disconnect() }
        }
        var sameNetwork = true
        var phases = 0
        val stopped = SpeedTestPlan.run(true, { sameNetwork }, { true }, { false }, SpeedTestMode.ECONOMY) { _, _, _ ->
            phases++
            sameNetwork = false
            1.0
        }
        check(stopped.status == SpeedStatus.NETWORK_CHANGED && stopped.downloadMbps == null && stopped.uploadMbps == null && phases == 1)
        // Stop in the middle of an actual HTTP body, not just between simulated phases.
        // One read is allowed through, then the next safety check must reject partial data.
        for (reason in listOf("network", "battery", "cancel")) {
            var bytesRead = 0
            var uploadStarted = false
            val run = {
                SpeedTestPlan.run(true, { reason != "network" || bytesRead == 0 },
                    { reason != "battery" || bytesRead == 0 },
                    { reason == "cancel" && bytesRead > 0 }, SpeedTestMode.ECONOMY) { direction, count, check ->
                    if (direction == SpeedDirection.UPLOAD) {
                        uploadStarted = true
                        upload(count)
                    } else {
                        download(count, count, checkTransfer = check, onProgress = { bytesRead += it })
                    }
                    1.0
                }
            }
            if (reason == "cancel") {
                try {
                    run()
                    error("Cancellation must propagate to the caller")
                } catch (_: java.util.concurrent.CancellationException) { }
            } else {
                val interrupted = run()
                check(interrupted.status == if (reason == "network") SpeedStatus.NETWORK_CHANGED else SpeedStatus.LOW_BATTERY)
                check(interrupted.downloadMbps == null && interrupted.uploadMbps == null)
            }
            check(bytesRead in 1 until SpeedTestMode.ECONOMY.downloadBytes && !uploadStarted)
            println("$reason: stopped after $bytesRead download bytes; upload was not started")
        }
        // A successful first direction must also be discarded if the upload loses the network.
        var bytesWritten = 0
        val uploadStopped = SpeedTestPlan.run(true, { bytesWritten == 0 }, { true }, { false }, SpeedTestMode.ECONOMY) { direction, count, check ->
            if (direction == SpeedDirection.UPLOAD) {
                upload(count, checkTransfer = check, onProgress = { bytesWritten += it })
            }
            1.0
        }
        check(bytesWritten in 1 until SpeedTestMode.ECONOMY.uploadBytes)
        check(uploadStopped.status == SpeedStatus.NETWORK_CHANGED && uploadStopped.downloadMbps == null && uploadStopped.uploadMbps == null)
        println("network: stopped during upload after $bytesWritten bytes; earlier download discarded")
        // The worker is blocked waiting for the rest of a real HTTP body. Verify that
        // the watchdog attempts disconnect independently; do not assume this JVM's
        // disconnect can interrupt an already blocked read on every platform.
        val stalled = connection("/stall")
        val abortStarted = CountDownLatch(1)
        val readerDone = CountDownLatch(1)
        val input = stalled.inputStream
        check(input.read() == 0x42)
        val watchdog = TransferWatchdog(100) {
            abortStarted.countDown()
            stalled.disconnect()
        }
        val reader = Thread {
            try { input.read() } catch (_: java.io.IOException) { }
            finally { readerDone.countDown() }
        }.apply { isDaemon = true; start() }
        try {
            check(abortStarted.await(5, TimeUnit.SECONDS)) { "watchdog did not attempt disconnect" }
            check(watchdog.expired)
        } finally {
            releaseStalledBody.countDown()
            watchdog.close()
        }
        check(readerDone.await(5, TimeUnit.SECONDS)) { "local reader did not finish after server resumed" }
        reader.join()
        val lateAbort = CountDownLatch(1)
        val completedWatchdog = TransferWatchdog(100) { lateAbort.countDown() }
        completedWatchdog.close()
        check(!lateAbort.await(300, TimeUnit.MILLISECONDS) && !completedWatchdog.expired)
        println("Stalled HTTP body: deadline watchdog attempted disconnect; completed transfer was disarmed")
        println("Fixed and chunked bodies verified; truncated/oversized responses, redirects, encoding and interrupted runs rejected")
    } finally {
        server.stop(0)
        executor.shutdownNow()
    }
}
