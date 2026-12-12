package com.doxaiz.netoptimizer.core.net

fun main() {
    val base = NetworkConditions(true, false, true, true, true, false, true, 12_000, 3_000)
    repeat(128) { mask ->
        val c = base.copy(
            validated = mask and 1 != 0,
            captivePortal = mask and 2 != 0,
            notCongested = mask and 4 != 0,
            notSuspended = mask and 8 != 0,
            notRoaming = mask and 16 != 0,
            temporarilyUnmetered = mask and 32 != 0,
            metered = mask and 64 != 0
        )
        val verdict = NetworkConditionPolicy.verdict(c)
        val expected = when {
            c.captivePortal || !c.validated || !c.notSuspended -> NetworkConditionLevel.UNUSABLE
            !c.notCongested || !c.notRoaming || (c.temporarilyUnmetered && c.metered) -> NetworkConditionLevel.CAUTION
            else -> NetworkConditionLevel.GOOD
        }
        check(verdict.level == expected)
        check(verdict.details.any { it.contains("не измеренная скорость") })
        check(verdict.details.any { it.contains("страницу входа") } == c.captivePortal)
        check(verdict.details.any { it.contains("не подтвердил доступ") } == !c.validated)
        check(verdict.details.any { it.contains("возможную перегрузку") } == !c.notCongested)
        if (expected == NetworkConditionLevel.UNUSABLE) check(verdict.headline == "Проверьте подключение перед замером.")
    }
    val absent = NetworkConditionPolicy.verdict(base.copy(downstreamKbps = 0, upstreamKbps = 0)).details.last()
    check(absent.contains("недоступна") && !absent.contains("0 кбит/с"))
    val one = NetworkConditionPolicy.verdict(base.copy(downstreamKbps = -1, upstreamKbps = 3_000)).details.last()
    check(one.contains("↑ 3000 кбит/с") && one.contains("данных нет"))
    val snapshot = NetworkConditionSnapshot(1, base.copy(validated = false), 1_000)
    check(snapshot.reliableFor(1, 999, 1_000) == false)
    check(snapshot.reliableFor(2, 999, 1_000) == null)
    check(snapshot.isFresh(1_000))
    check(snapshot.isFresh(11_000))
    check(!snapshot.isFresh(11_001))
    check(!snapshot.isFresh(999))
    check(!snapshot.copy(observedAtElapsedMs = -1).isFresh(0))
    check(!(null as NetworkConditionSnapshot?).isFresh(1_000))
    println("Freshness boundaries: recent, expired, future and missing observations verified")
    println("128 synthetic network states: comparison policy unchanged, status reasons and bandwidth wording verified")
}
