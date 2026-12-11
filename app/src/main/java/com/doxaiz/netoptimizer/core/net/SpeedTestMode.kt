package com.doxaiz.netoptimizer.core.net

/** Payload limits, not a cap on protocol overhead or traffic from other apps. */
enum class SpeedTestMode(val label: String, val downloadBytes: Int, val uploadBytes: Int) {
    ECONOMY("Экономный", 2_000_000, 1_000_000),
    FULL("Полный", 10_000_000, 5_000_000);

    fun bytesFor(direction: SpeedDirection): Int = when (direction) {
        SpeedDirection.DOWNLOAD -> downloadBytes
        SpeedDirection.UPLOAD -> uploadBytes
    }

    val payloadMegabytes: Int get() = (downloadBytes + uploadBytes) / 1_000_000
}
