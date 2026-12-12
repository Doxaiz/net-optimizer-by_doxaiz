package com.doxaiz.netoptimizer.core.traffic

import java.util.concurrent.CancellationException

/** A missing keyboard identity or failed service lookup is not proof that a target is safe. */
internal fun protectedInputPackages(
    currentKeyboard: () -> String?,
    enabledAccessibility: () -> List<String>
): Set<String>? {
    return try {
        val keyboard = currentKeyboard()?.takeIf { it.isNotBlank() } ?: return null
        val services = enabledAccessibility()
        if (services.any { it.isBlank() }) null else (services + keyboard).toSet()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
