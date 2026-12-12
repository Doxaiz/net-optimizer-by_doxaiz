package com.doxaiz.netoptimizer.core.traffic

import java.util.concurrent.CancellationException

/** Android counters may be unavailable or throw on a vendor build; never invent zero values. */
internal object MobileCounterRead {
    fun read(block: () -> MobileCounters?): MobileCounters? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
