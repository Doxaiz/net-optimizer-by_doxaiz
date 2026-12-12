package com.doxaiz.netoptimizer.core.dns

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress

/** One connected, unencrypted DNS/UDP attempt. The caller owns and binds the socket. */
internal object DnsUdpProbe {
    private const val MAX_RESPONSE_BYTES = 512

    fun measure(socket: DatagramSocket, destination: InetSocketAddress, timeoutMs: Int = 1_500): Int {
        require(timeoutMs > 0)
        return try {
            socket.soTimeout = timeoutMs
            val query = DnsWire.query()
            socket.connect(destination)
            val start = System.nanoTime()
            socket.send(DatagramPacket(query, query.size, destination))
            // One extra byte lets us distinguish a 512-byte reply from a larger
            // datagram silently truncated by DatagramSocket.receive().
            val buf = ByteArray(MAX_RESPONSE_BYTES + 1)
            val response = DatagramPacket(buf, buf.size)
            socket.receive(response)
            if (response.length > MAX_RESPONSE_BYTES || !DnsWire.validResponse(query, buf, response.length)) return -1
            val elapsedMs = (System.nanoTime() - start) / 1_000_000
            elapsedMs.takeIf { it in 0..Int.MAX_VALUE.toLong() }?.toInt() ?: -1
        } catch (_: Exception) {
            -1
        }
    }
}
