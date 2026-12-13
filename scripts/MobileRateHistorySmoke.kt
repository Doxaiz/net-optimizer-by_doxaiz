package com.doxaiz.netoptimizer.core.traffic

fun main() {
    check(MobileRateHistory.peaks(emptyList()) == null)
    check(MobileRateHistory.peaks(listOf(MobileRate(1.0, 2.0))) == null)
    check(MobileRateHistory.peaks(listOf(MobileRate(10.0, 1.0), MobileRate(2.0, 20.0))) == MobileRatePeaks(2, 10.0, 20.0))
    for (bad in listOf(-1.0, Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)) {
        check(MobileRateHistory.peaks(listOf(MobileRate(1.0, 1.0), MobileRate(bad, 1.0))) == null)
        check(MobileRateHistory.peaks(listOf(MobileRate(1.0, 1.0), MobileRate(1.0, bad))) == null)
    }
    val random = java.util.Random(42)
    repeat(10_000) {
        val values = List(random.nextInt(150) + 2) { MobileRate(random.nextInt(100_000).toDouble(), random.nextInt(100_000).toDouble()) }
        val expected = values.takeLast(30)
        val result = requireNotNull(MobileRateHistory.peaks(values))
        check(result.samples == expected.size)
        check(result.received == expected.maxOf { it.rxBytesPerSecond })
        check(result.sent == expected.maxOf { it.txBytesPerSecond })
    }
    val huge = List(100_000) { MobileRate(it.toDouble(), (100_000 - it).toDouble()) }
    check(MobileRateHistory.peaks(huge) == MobileRatePeaks(30, 99_999.0, 30.0))
    println("Mobile rate history: independent peaks, invalid samples and 10,000 synthetic histories checked")
    println("Interval averages, not per-app traffic, current speed-test throughput or peak instantaneous speed")
}
