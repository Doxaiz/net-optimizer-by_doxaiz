package com.doxaiz.netoptimizer.core.traffic

/** Drops baseline on observed default-network loss/change, even if its handle later returns. */
internal class MobileRateContinuity {
    private var generation: Any = Any()
    private var previous: MobileCounters? = null

    @Synchronized fun networkChanged() {
        generation = Any()
        previous = null
    }

    @Synchronized fun token(): Any = generation

    /** A network event during a counter read invalidates both that read and the prior baseline. */
    @Synchronized fun record(current: MobileCounters?, readToken: Any): MobileRate? {
        if (readToken !== generation || current == null) {
            previous = null
            return null
        }
        val rate = TrafficRate.between(previous, current)
        previous = current
        return rate
    }

    @Synchronized fun current(token: Any): Boolean = token === generation
}
