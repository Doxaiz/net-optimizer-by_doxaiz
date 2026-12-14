package com.doxaiz.netoptimizer.core.cellular

/** Heuristic RSRP display categories, not signal quality, throughput, or game latency. */
internal enum class SignalStrengthLevel { HIGH, MODERATE, LOW, VERY_LOW }

internal object SignalStrengthDescription {
    fun level(rsrp: Int): SignalStrengthLevel? = when {
        rsrp !in -160..-30 -> null
        rsrp >= -80 -> SignalStrengthLevel.HIGH
        rsrp >= -95 -> SignalStrengthLevel.MODERATE
        rsrp >= -105 -> SignalStrengthLevel.LOW
        else -> SignalStrengthLevel.VERY_LOW
    }

    fun text(rsrp: Int, technology: String, freshness: SignalFreshnessStatus): String? {
        if (!SignalFreshness.canDisplay(freshness) || technology !in setOf("4G", "5G")) return null
        val level = when (level(rsrp) ?: return null) {
            SignalStrengthLevel.HIGH -> "высокий"
            SignalStrengthLevel.MODERATE -> "умеренный"
            SignalStrengthLevel.LOW -> "низкий"
            SignalStrengthLevel.VERY_LOW -> "очень низкий"
        }
        return "Условный уровень RSRP: $level. Скорость и пинг по нему не определить."
    }
}
