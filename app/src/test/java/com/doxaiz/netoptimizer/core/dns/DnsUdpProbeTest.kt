package com.doxaiz.netoptimizer.core.dns

import org.junit.Assert.*
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicReference

class DnsUdpProbeTest {
    private val loopback = InetAddress.getByName("127.0.0.1")

    private fun answer(query: ByteArray): ByteArray = query.copyOf().also {
        it[2] = 0x81.toByte(); it[3] = 0x80.toByte(); it[7] = 1
    } + byteArrayOf(0xc0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 1, 2, 3, 4)

    private fun exactly512(query: ByteArray): ByteArray {
        val base = answer(query).also { it[11] = 1 }
        val dataLength = 512 - base.size - 11
        check(dataLength >= 0)
        return base + byteArrayOf(0, 0, 16, 0, 1, 0, 0, 0, 60,
            (dataLength shr 8).toByte(), dataLength.toByte()) + ByteArray(dataLength)
    }

    private fun exchange(response: (ByteArray) -> ByteArray?): Int {
        DatagramSocket(InetSocketAddress(loopback, 0)).use { server ->
            server.soTimeout = 5_000
            val error = AtomicReference<Throwable?>()
            val worker = Thread {
                try {
                    val packet = DatagramPacket(ByteArray(512), 512)
                    server.receive(packet)
                    val bytes = response(packet.data.copyOf(packet.length))
                    if (bytes != null) server.send(DatagramPacket(bytes, bytes.size, packet.socketAddress))
                } catch (t: Throwable) { error.set(t) }
            }.apply { isDaemon = true; start() }
            val result = DatagramSocket().use { client ->
                DnsUdpProbe.measure(client, InetSocketAddress(loopback, server.localPort), 1_500)
            }
            worker.join(5_000)
            assertFalse("local DNS server did not finish", worker.isAlive)
            error.get()?.let { throw AssertionError("local DNS server failed", it) }
            return result
        }
    }

    @Test fun acceptsCompleteMatchingResponse() {
        assertTrue(exchange { answer(it) } >= 0)
    }

    @Test fun rejectsWrongTransactionAndMissingResponse() {
        assertEquals(-1, exchange { answer(it).also { p -> p[0] = (p[0].toInt() xor 1).toByte() } })
        assertEquals(-1, exchange { null })
    }

    @Test fun rejectsOversizeDatagramEvenWhenIts512BytePrefixIsValid() {
        assertTrue(exchange { query -> exactly512(query).also { assertTrue(DnsWire.validResponse(query, it, it.size)) } } >= 0)
        assertEquals(-1, exchange { query ->
            val prefix = exactly512(query)
            assertTrue(DnsWire.validResponse(query, prefix, prefix.size))
            prefix + byteArrayOf(1)
        })
    }
}
