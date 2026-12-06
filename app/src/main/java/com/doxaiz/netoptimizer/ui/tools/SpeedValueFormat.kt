package com.doxaiz.netoptimizer.ui.tools

import java.util.Locale

/** Positive measurements below the display resolution must not appear as zero. */
internal object SpeedValueFormat {
    /** Signed differences may be zero or negative; invalid values are unavailable. */
    fun difference(value: Double?, locale: Locale = Locale.getDefault()): String {
        if (value == null || !value.isFinite()) return "разница недоступна"
        if (kotlin.math.abs(value) < 0.05) return "разница ≈${String.format(locale, "%.1f", 0.0)} Мбит/с"
        val number = String.format(locale, "%+.1f", value)
        return "разница $number Мбит/с"
    }

    fun mbps(value: Double?, locale: Locale = Locale.getDefault()): String? {
        if (value == null || !value.isFinite() || value <= 0.0) return null
        return if (value < 0.1) "<" + String.format(locale, "%.1f", 0.1)
        else String.format(locale, "%.1f", value)
    }
}
