package com.doxaiz.netoptimizer.core.net

import java.io.IOException
import java.io.InputStream

/** Validate and count a bounded HTTP payload; incomplete bytes are never a speed result. */
internal object DownloadProgress {
    fun acceptsHeaders(status: Int, encoding: String?, declaredLength: Long, expectedBytes: Int): Boolean =
        expectedBytes > 0 && status == 200 &&
            (encoding == null || encoding.equals("identity", ignoreCase = true)) &&
            (declaredLength == -1L || declaredLength == expectedBytes.toLong())

    /** Read at most expectedBytes plus one byte to detect an unbounded response. */
    fun read(
        input: InputStream,
        buffer: ByteArray,
        expectedBytes: Int,
        declaredLength: Long,
        check: () -> Unit,
        onRead: (Int) -> Unit
    ): Boolean {
        require(buffer.isNotEmpty() && expectedBytes > 0)
        require(declaredLength == -1L || declaredLength == expectedBytes.toLong())
        var received = 0
        while (received < expectedBytes) {
            check()
            val limit = minOf(buffer.size, expectedBytes - received)
            val n = input.read(buffer, 0, limit)
            if (n < 0) return false
            // A broken stream returning zero would otherwise loop until the overall deadline.
            if (n == 0 || n > limit) throw IOException("Download stream made invalid progress")
            received += n
            onRead(n)
        }
        check()
        // Without Content-Length, reject an oversized body, reading only one extra byte.
        return declaredLength >= 0 || input.read() == -1
    }
}
