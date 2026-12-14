package com.doxaiz.netoptimizer.core.net
import android.content.Context
import android.net.Network
import android.net.NetworkCapabilities
import android.net.FakeNetwork
object CellularNetwork { fun active(c: Context): Network? = FakeNetwork.network; fun batteryOk(c: Context) = true; fun isDirectCellular(c: NetworkCapabilities) = true }
data class PingTarget(val name: String, val host: String, val port: Int, val hint: String)
class PingResult(val avgMs: Int = 42,val attemptsMade: Int = 1,val successfulAttempts: Int = 1)
class PingTester(c: Context) { suspend fun test(t: PingTarget): PingResult = PingResult() }
