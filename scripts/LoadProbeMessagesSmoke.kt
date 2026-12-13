package com.doxaiz.netoptimizer.core.traffic

import com.doxaiz.netoptimizer.core.net.PingResultValidity
import com.doxaiz.netoptimizer.core.net.PingStatus

fun main() {
    var count = 0
    for (status in PingStatus.entries) for (validity in PingResultValidity.entries) for (repeated in listOf(false, true)) {
        val text = LoadProbeMessages.unsuccessful(status, validity, repeated)
        check(text.isNotBlank())
        if (status != PingStatus.COMPLETED || validity == PingResultValidity.INVALID) check("4 успешных" !in text)
        if (status == PingStatus.BUSY) check(text == LoadProbeMessages.BUSY)
        count++
    }
    check("4 успешных" in LoadProbeMessages.unsuccessful(PingStatus.COMPLETED, PingResultValidity.NO_RESPONSE, true))
    println("$count load comparison failure combinations: no invented TCP failures for stopped or invalid tests")
}
