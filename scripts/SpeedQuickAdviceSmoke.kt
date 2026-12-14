package com.doxaiz.netoptimizer.core.net

fun main() {
    fun result(down: Double?, up: Double?) = SpeedResult(down, up, SpeedStatus.COMPLETED)
    check(speedQuickAdvice(result(null, null)) == null)
    check(speedQuickAdvice(result(10.0, 10.0)) == null)
    check(speedQuickAdvice(result(0.0, Double.NaN)) == null)
    check(speedQuickAdvice(result(1.0, null))?.contains("скачивание ниже 2 Мбит/с") == true)
    check(speedQuickAdvice(result(null, 0.5))?.contains("отдача ниже 1 Мбит/с") == true)
    check(speedQuickAdvice(result(1.0, 0.5).copy(status = SpeedStatus.NETWORK_CHANGED)) == null)
    val latency = LoadedLatency(20, 121, 3, 3)
    check(speedQuickAdvice(result(10.0, 10.0).copy(downloadLatency = latency))?.contains("при скачивании") == true)
    check(speedQuickAdvice(result(null, 10.0).copy(downloadLatency = latency)) == null)
    check(speedQuickAdvice(result(10.0, 10.0).copy(downloadLatency = latency.copy(loadedSuccesses = 2))) == null)
    check(speedQuickAdvice(result(10.0, 10.0).copy(uploadLatency = latency))?.contains("при отдаче") == true)
    println("Speed advice: missing, invalid, interrupted, partial, loaded and insufficient-sample results checked")
    println("Synthetic results only; not a physical speed test or proof of improvement")
}
