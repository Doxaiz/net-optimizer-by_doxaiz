package com.doxaiz.netoptimizer.ui.tools

import java.util.Locale

/** Positive measurements below the display resolution must not appear as zero. */
internal object SpeedValueFormat {
    fun mbps(value: Double?, locale: Locale = Locale.getDefault()): String? {
        if (value == null || !value.isFinite() || value <= 0.0) return null
        return if (value < 0.1) "<" + String.format(locale, "%.1f", 0.1)
        else String.format(locale, "%.1f", value)
    }
}
