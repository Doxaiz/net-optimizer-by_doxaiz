package com.doxaiz.netoptimizer.core.traffic

// Stand-in for Android-dependent TrafficMonitor.kt; fields mirror the production model.
data class AppTraffic(val uid: Int, val label: String, val packageNames: List<String>, val rxBytes: Long,
    val txBytes: Long, val systemProtected: Boolean, val outsideForegroundBytes: Long? = null) {
    val totalBytes: Long get() = saturatedAdd(rxBytes, txBytes)
}
