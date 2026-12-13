package com.doxaiz.netoptimizer.core.traffic

/** Peaks are independent interval averages, not instantaneous speeds or per-app usage. */
internal data class MobileRatePeaks(val samples: Int, val received: Double, val sent: Double)

internal object MobileRateHistory {
    const val MAX_SAMPLES = 30

    /** Invalid points invalidate the summary rather than creating an artificial continuous series. */
    fun peaks(samples: List<MobileRate>): MobileRatePeaks? {
        val recent = samples.takeLast(MAX_SAMPLES)
        if (recent.size < 2 || recent.any {
                !it.rxBytesPerSecond.isFinite() || it.rxBytesPerSecond < 0 ||
                    !it.txBytesPerSecond.isFinite() || it.txBytesPerSecond < 0
            }) return null
        return MobileRatePeaks(recent.size, recent.maxOf { it.rxBytesPerSecond }, recent.maxOf { it.txBytesPerSecond })
    }
}
