package com.doxaiz.netoptimizer.core.dns

// JVM stand-in for Android-dependent DnsBenchmark.kt.
data class DnsServer(val name: String, val ip: String, val hint: String,
                     val ms: Int = -1, val answered: Int? = null, val busy: Boolean = false)
