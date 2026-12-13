package com.doxaiz.netoptimizer.core.data

// Minimal JVM stand-in for the Room entity; field names and types match the export input.
data class SessionEntity(
    val id: Long, val name: String, val timestamp: Long, val mode: String,
    val durationSec: Long, val avgPingMs: Int, val maxPingMs: Int, val lossPercent: Int,
    val avgSpeedMbps: Double, val dropsCount: Int, val avgRsrp: Int, val band: String,
    val dnsName: String, val operator: String, val pingHistory: String, val pinned: Boolean
)
