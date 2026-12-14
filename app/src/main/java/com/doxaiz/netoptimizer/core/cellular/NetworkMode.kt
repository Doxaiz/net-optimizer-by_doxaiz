package com.doxaiz.netoptimizer.core.cellular

import android.content.Context

/** Сохранённые предпочтения не применяются автоматически: проверка VoLTE не реализована. */
enum class NetworkMode(val label: String, val typeValue: Int) {
    AUTO("Авто (4G/5G)", 10),
    LTE_ONLY("Только 4G (LTE)", 11),
    NR_ONLY("Только 5G (NR)", 23),
    NR_LTE("NR/LTE (5G приоритет)", 24)
}

/** Сохранение желаемого режима сети (переживает перезагрузку) */
object NetworkModePrefs {
    private const val PREFS = "doxaiz_network_mode"
    private const val KEY = "mode"

    fun save(context: Context, mode: NetworkMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, mode.name).apply()
    }

    fun load(context: Context): NetworkMode {
        val name = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return name?.let { runCatching { NetworkMode.valueOf(it) }.getOrNull() } ?: NetworkMode.AUTO
    }
}
