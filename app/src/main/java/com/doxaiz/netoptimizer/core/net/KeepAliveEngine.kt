package com.doxaiz.netoptimizer.core.net

import android.content.Context
import com.doxaiz.netoptimizer.core.dns.DnsWire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.net.DatagramPacket
import java.net.InetAddress

enum class KeepAliveProfile(val intervalMs: Long, val label: String) {
    ECO(30_000, "Эко (от батареи)"),
    BALANCE(10_000, "Баланс"),
    MAX(3_000, "Макс. отклик (игры и USB)")
}

/** Experimental foreground UDP traffic. It cannot guarantee modem state or improve latency. */
class KeepAliveEngine(private val context: Context) {
    private val loop = KeepAliveLoop { pulse() }
    val state = loop.state

    fun start(scope: CoroutineScope, profile: KeepAliveProfile) = loop.start(scope, profile.intervalMs)
    fun stop() = loop.stop()

    private suspend fun pulse(): KeepAliveStatus {
        currentCoroutineContext().ensureActive()
        if (!CellularNetwork.batteryOk(context)) return KeepAliveStatus.PAUSED_BATTERY
        val network = CellularNetwork.active(context) ?: return KeepAliveStatus.PAUSED_NO_CELLULAR
        fun interruption(): KeepAliveStatus? = when {
            !CellularNetwork.batteryOk(context) -> KeepAliveStatus.PAUSED_BATTERY
            CellularNetwork.active(context) != network -> KeepAliveStatus.PAUSED_NO_CELLULAR
            else -> null
        }
        return SharedKeepAlivePulse.runner.send(
            interruption = ::interruption,
            bind = { network.bindSocket(it) },
            send = { socket ->
                val address = InetAddress.getByAddress(byteArrayOf(1, 1, 1, 1))
                val data = DnsWire.query() // example.com A query; response is not read
                socket.send(DatagramPacket(data, data.size, address, 53))
            }
        )
    }
}

fun KeepAliveStatus.description(): String = when (this) {
    KeepAliveStatus.STOPPED -> "Выключен"
    KeepAliveStatus.STARTING -> "Запускается"
    KeepAliveStatus.SENT -> "Пакет отправлен системой; доставка не проверяется"
    KeepAliveStatus.PAUSED_NO_CELLULAR -> "Пауза: нет активной мобильной сети"
    KeepAliveStatus.PAUSED_BATTERY -> "Пауза: заряд ниже 20% или неизвестен"
    KeepAliveStatus.SEND_FAILED -> "Не удалось отправить пакет; будет повторная попытка"
    KeepAliveStatus.BUSY -> "Предыдущие запросы ещё завершаются; будет повторная попытка"
}
