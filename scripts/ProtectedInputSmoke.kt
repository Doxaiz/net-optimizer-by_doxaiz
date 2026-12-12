package com.doxaiz.netoptimizer.core.traffic

import java.util.concurrent.CancellationException

/** Local fail-closed check; supplied data are simulations, not Android service state. */
fun main() {
    val keyboard = "org.example.keyboard"
    val reader = "org.example.reader"
    check(protectedInputPackages({ keyboard }, { listOf(reader, reader) }) == setOf(keyboard, reader))
    check(protectedInputPackages({ keyboard }, { emptyList() }) == setOf(keyboard))
    check(protectedInputPackages({ null }, { error("must not query services") }) == null)
    check(protectedInputPackages({ " " }, { emptyList() }) == null)
    check(protectedInputPackages({ keyboard }, { listOf("") }) == null)
    check(protectedInputPackages({ keyboard }, { throw SecurityException() }) == null)
    try {
        protectedInputPackages({ keyboard }, { throw CancellationException() })
        error("cancellation was swallowed")
    } catch (_: CancellationException) { }
    var current = keyboard
    check(keyboard in protectedInputPackages({ current }, { listOf(reader) })!!)
    current = "org.example.other"
    check(keyboard !in protectedInputPackages({ current }, { listOf(reader) })!!)
    println("Input protection: current roles, missing data, errors, changes and cancellation verified")
}
