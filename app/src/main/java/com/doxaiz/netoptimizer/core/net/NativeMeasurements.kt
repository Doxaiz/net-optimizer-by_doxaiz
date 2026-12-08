package com.doxaiz.netoptimizer.core.net

/** Narrow JNI bridge. Kotlin remains the fallback on JVM tests or unsupported builds. */
internal object NativeMeasurements {
    private const val MAX_SAMPLES = 4096

    internal val available: Boolean = try {
        System.loadLibrary("netoptimizer_core")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    } catch (_: SecurityException) {
        false
    }

    private external fun tcpNative(samples: IntArray): IntArray?
    private external fun medianNative(samples: IntArray, minimum: Int): Int

    fun tcp(samples: List<Int>): TcpProbeSummary? {
        if (!available || samples.size > MAX_SAMPLES) return null
        val result = try { tcpNative(samples.toIntArray()) } catch (_: LinkageError) { return null }
        return result?.let { checkedTcp(samples, it) }
    }

    /** Structural checks do not prove exact arithmetic; differential tests check that separately. */
    internal fun checkedTcp(samples: List<Int>, result: IntArray): TcpProbeSummary? {
        if (result.size != 5 || result[0] != samples.size || result[1] !in 0..samples.size) return null
        val valid = samples.filter { it >= 0 }
        val successes = result[1]
        if (successes != valid.size) return null
        val expectedFailures = if (samples.isEmpty()) -1 else ((samples.size - successes).toLong() * 100 / samples.size).toInt()
        if (result[4] != expectedFailures) return null
        if (successes == 0) {
            if (result[2] != -1 || result[3] != -1) return null
        } else {
            val minimum = valid.min()
            val maximum = valid.max()
            if (result[2] !in minimum..maximum) return null
            if (successes == 1) {
                if (result[3] != -1) return null
            } else if (result[3] !in 0..(maximum - minimum)) return null
        }
        return TcpProbeSummary(result[0], successes, result[2], result[3], result[4])
    }

    /** -1 means no median; null means use Kotlin instead. */
    fun median(samples: List<Int>, minimum: Int): Int? {
        if (!available || minimum <= 0 || samples.size > MAX_SAMPLES) return null
        val result = try { medianNative(samples.toIntArray(), minimum) } catch (_: LinkageError) { return null }
        return checkedMedian(samples, minimum, result)
    }

    /** Reject impossible JNI output; null asks the caller to calculate in Kotlin. */
    internal fun checkedMedian(samples: List<Int>, minimum: Int, result: Int): Int? {
        if (minimum <= 0) return null
        var count = 0
        var minimumValue = Int.MAX_VALUE
        var maximumValue = 0
        for (value in samples) if (value >= 0) {
            count++
            minimumValue = minOf(minimumValue, value)
            maximumValue = maxOf(maximumValue, value)
        }
        if (count < minimum) return result.takeIf { it == -1 }
        return result.takeIf { it in minimumValue..maximumValue }
    }
}
