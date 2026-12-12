package com.doxaiz.netoptimizer.core.traffic

fun main() {
    fun sample(start: Long, network: Long = 1, rx: Long = 100, tx: Long = 200, rxStep: Long = 500, txStep: Long = 100) =
        checkNotNull(MobileLoadWindow.result((0..5).map { index ->
            MobileCounters(network, start + index * 2_000L, rx + index * rxStep, tx + index * txStep)
        }))
    val first = sample(1_000)
    val second = sample(12_000, rx = 3_000, tx = 1_000, rxStep = 100, txStep = 200)
    val report = MobileLoadComparisonReportBuilder.build(first, second, 22_000, true)
    check(report.headline == "Изменение средней передачи: ↓ −200 Б/с · ↑ +50 Б/с")
    check("после замера, а не непрерывно" in report.explanation)
    check("не доказывает причину или ускорение" in report.explanation)
    check("10 минут" in report.explanation)
    for (reliability in listOf<Boolean?>(null, false)) {
        val failed = MobileLoadComparisonReportBuilder.build(first, second, 22_000, reliability)
        check(failed.headline.startsWith("Разница недоступна:"))
        check(failed.explanation.isEmpty())
    }
    check(MobileLoadComparisonReportBuilder.build(first, sample(12_000, network = 2), 22_000, true).headline.contains("сети различаются"))
    check(MobileLoadComparisonReportBuilder.build(first, second, 611_000, true).headline.contains("10 минут"))
    val idleBefore = sample(1_000, rxStep = 0, txStep = 0)
    val idleAfter = sample(12_000, rx = 100, tx = 200, rxStep = 0, txStep = 0)
    check(MobileLoadComparisonReportBuilder.build(idleBefore, idleAfter, 22_000, true).headline.contains("≈0 Б/с"))
    println("Mobile load comparison: accurate deltas and zero, no causal claim, incompatible conditions stay hidden")
}
