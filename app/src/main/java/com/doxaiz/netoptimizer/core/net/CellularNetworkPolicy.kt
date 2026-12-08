package com.doxaiz.netoptimizer.core.net

/** A VPN may report cellular and Wi-Fi transports at once or change its underlying network. */
internal object CellularNetworkPolicy {
    fun isDirectCellular(cellular: Boolean, internet: Boolean, vpn: Boolean): Boolean =
        cellular && internet && !vpn
}
