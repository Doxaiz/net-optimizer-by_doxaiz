package com.doxaiz.netoptimizer.core.net

/** Minimal model matching PingTester.kt for the local parser test; no Android dependency. */
data class PingTarget(val name: String, val host: String, val port: Int, val hint: String)
