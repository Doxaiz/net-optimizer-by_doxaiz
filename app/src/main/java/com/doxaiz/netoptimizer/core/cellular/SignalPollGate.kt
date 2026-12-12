package com.doxaiz.netoptimizer.core.cellular

/** A cancelled foreground poll may still return from a blocking vendor API. */
internal class SignalPollGate {
    private var current: Any? = null

    @Synchronized fun start(): Any = Any().also { current = it }
    @Synchronized fun stop() { current = null }

    /** Keep the generation check and its short state update or queue read atomic. */
    @Synchronized fun <T> ifCurrent(token: Any, action: () -> T): T? =
        if (current === token) action() else null
}
