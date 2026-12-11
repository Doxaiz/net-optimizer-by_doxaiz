package com.doxaiz.netoptimizer.core.net

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CancellationException

class DownloadProgressTest {
    @Test fun validatesHttpStatusEncodingAndDeclaredLength() {
        assertTrue(DownloadProgress.acceptsHeaders(200, null, 8, 8))
        assertTrue(DownloadProgress.acceptsHeaders(200, "IdEnTiTy", -1, 8))
        assertFalse(DownloadProgress.acceptsHeaders(302, null, 8, 8))
        assertFalse(DownloadProgress.acceptsHeaders(200, "gzip", 8, 8))
        assertFalse(DownloadProgress.acceptsHeaders(200, null, 7, 8))
        assertFalse(DownloadProgress.acceptsHeaders(200, null, -2, 8))
        assertFalse(DownloadProgress.acceptsHeaders(200, null, -1, 0))
    }

    @Test fun acceptsExactBodyAndNeverCountsExtraByteAsProgress() {
        val progress = mutableListOf<Int>()
        val bytes = ByteArray(8) { it.toByte() }
        assertTrue(DownloadProgress.read(ByteArrayInputStream(bytes), ByteArray(3), 8, 8, {}, { progress.add(it) }))
        assertEquals(listOf(3, 3, 2), progress)
        progress.clear()
        assertTrue(DownloadProgress.read(ByteArrayInputStream(bytes), ByteArray(3), 8, -1, {}, { progress.add(it) }))
        assertFalse(DownloadProgress.read(ByteArrayInputStream(bytes + byteArrayOf(9)), ByteArray(3), 8, -1, {}, { progress.add(it) }))
        assertEquals(16, progress.sum())
    }

    @Test fun truncatedBodiesAndBrokenStreamsCannotProduceASpeed() {
        assertFalse(DownloadProgress.read(ByteArrayInputStream(ByteArray(7)), ByteArray(3), 8, 8, {}, {}))
        val stuck = object : InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int = 0
        }
        assertThrows(IOException::class.java) { DownloadProgress.read(stuck, ByteArray(4), 8, -1, {}, {}) }
        assertThrows(IllegalArgumentException::class.java) { DownloadProgress.read(ByteArrayInputStream(ByteArray(0)), ByteArray(0), 8, -1, {}, {}) }
    }

    @Test fun cancellationStopsReadingAndPropagates() {
        var checks = 0
        var bytes = 0
        assertThrows(CancellationException::class.java) {
            DownloadProgress.read(ByteArrayInputStream(ByteArray(10)), ByteArray(3), 10, -1,
                { if (++checks == 2) throw CancellationException() }, { bytes += it })
        }
        assertEquals(3, bytes)
    }
}
