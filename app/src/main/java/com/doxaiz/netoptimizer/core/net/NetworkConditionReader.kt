package com.doxaiz.netoptimizer.core.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock

/** Reads only public, documented capability flags for the active cellular network. */
internal object NetworkConditionReader {
    fun read(context: Context): NetworkConditions? = readSnapshot(context)?.conditions

    fun readSnapshot(context: Context): NetworkConditionSnapshot? {
        return try {
            val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
            val network = manager.activeNetwork ?: return null
            // Record before querying capabilities, so a sample completing during the query
            // cannot mistake an older read for a post-sample observation.
            val observedAtElapsedMs = SystemClock.elapsedRealtime()
            val caps = manager.getNetworkCapabilities(network) ?: return null
            if (!CellularNetwork.isDirectCellular(caps)) return null
            val conditions = NetworkConditions(
                validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                captivePortal = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
                notCongested = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_CONGESTED),
                notSuspended = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED),
                notRoaming = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING),
                temporarilyUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_TEMPORARILY_NOT_METERED),
                metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                downstreamKbps = caps.linkDownstreamBandwidthKbps,
                upstreamKbps = caps.linkUpstreamBandwidthKbps
            )
            if (manager.activeNetwork != network) return null
            NetworkConditionSnapshot(network.networkHandle, conditions, observedAtElapsedMs)
        } catch (_: Exception) { null }
    }
}
