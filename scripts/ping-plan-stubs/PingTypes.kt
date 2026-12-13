package com.doxaiz.netoptimizer.core.net

// JVM stand-ins for Android-dependent PingTester and JNI, matching the production fields.
data class PingTarget(val name: String, val host: String, val port: Int, val hint: String)
enum class PingStatus { COMPLETED, NO_CELLULAR, NETWORK_CHANGED, NETWORK_CHECK_UNAVAILABLE, RESOLUTION_FAILED, LOW_BATTERY, BUSY, TIMED_OUT }
data class PingResult(val target: PingTarget, val avgMs: Int, val jitterMs: Int, val lossPercent: Int,
    val ok: Boolean, val attemptsMade: Int, val successfulAttempts: Int, val status: PingStatus,
    val medianMs: Int? = null, val maximumMs: Int? = null)
class NameResolutionCapacityException : Exception()
class TcpCapacityException : Exception()
@Suppress("UNUSED_PARAMETER")
object NativeMeasurements {
    fun tcp(samples: List<Int>): TcpProbeSummary? = null
    fun median(samples: List<Int>, minSuccesses: Int): Int? = null
}
