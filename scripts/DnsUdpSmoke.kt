package com.doxaiz.netoptimizer.core.dns

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicReference

/** Loopback UDP test of the production DNS probe; never contacts a public resolver. */
fun main() {
    val loopback = InetAddress.getByName("127.0.0.1")
    fun answer(query: ByteArray): ByteArray = query.copyOf().also {
        it[2] = 0x81.toByte(); it[3] = 0x80.toByte(); it[7] = 1
    } + byteArrayOf(0xc0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 1, 2, 3, 4)
    fun exactly512(query: ByteArray): ByteArray {
        val base = answer(query).also { it[11] = 1 }
        val size = 512 - base.size - 11
        check(size >= 0)
        return base + byteArrayOf(0, 0, 16, 0, 1, 0, 0, 0, 60, (size shr 8).toByte(), size.toByte()) + ByteArray(size)
    }
    fun exchange(kind: String): Int = DatagramSocket(InetSocketAddress(loopback, 0)).use { server ->
        server.soTimeout = 5_000
        val failure = AtomicReference<Throwable?>()
        val worker = Thread {
            try {
                val packet = DatagramPacket(ByteArray(512), 512)
                server.receive(packet)
                val query = packet.data.copyOf(packet.length)
                val response = when (kind) {
                    "valid", "foreign" -> answer(query)
                    "bad-id" -> answer(query).also { it[0] = (it[0].toInt() xor 1).toByte() }
                    "exact", "oversize" -> exactly512(query).also { check(DnsWire.validResponse(query, it, it.size)) }
                    "timeout" -> null
                    else -> error("unknown case")
                }
                if (kind == "foreign") {
                    // A connected socket should ignore a forged response from another port.
                    DatagramSocket(InetSocketAddress(loopback, 0)).use { other ->
                        val forged = answer(query).also { it[0] = (it[0].toInt() xor 1).toByte() }
                        other.send(DatagramPacket(forged, forged.size, packet.socketAddress))
                    }
                    Thread.sleep(100) // Give the wrong-port datagram a head start.
                }
                if (response != null) {
                    val bytes = if (kind == "oversize") response + byteArrayOf(1) else response
                    server.send(DatagramPacket(bytes, bytes.size, packet.socketAddress))
                }
            } catch (t: Throwable) { failure.set(t) }
        }.apply { isDaemon = true; start() }
        val result = DatagramSocket().use { DnsUdpProbe.measure(it, InetSocketAddress(loopback, server.localPort), 1_000) }
        worker.join(5_000)
        check(!worker.isAlive) { "local DNS server did not finish" }
        failure.get()?.let { throw AssertionError("local DNS server failed", it) }
        result
    }
    for (case in listOf("valid", "exact", "foreign")) {
        check(exchange(case) >= 0) { "$case response was rejected" }
        println("$case: accepted")
    }
    for (case in listOf("bad-id", "oversize", "timeout")) {
        check(exchange(case) == -1) { "$case response was accepted" }
        println("$case: rejected")
    }
    println("Loopback DNS/UDP probe verified; no public network used")
}
