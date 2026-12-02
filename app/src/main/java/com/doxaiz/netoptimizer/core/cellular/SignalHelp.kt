package com.doxaiz.netoptimizer.core.cellular

/** Guidance only. A setting is not proof that Android or the modem supplies cell data. */
enum class SignalHelp { PERMISSION_NEEDED, AVAILABLE, LOCATION_OFF, WAITING }

object SignalHelpPolicy {
    fun choose(hasFineLocation: Boolean, locationEnabled: Boolean?, hasDisplayableSignal: Boolean): SignalHelp = when {
        !hasFineLocation -> SignalHelp.PERMISSION_NEEDED
        hasDisplayableSignal -> SignalHelp.AVAILABLE
        locationEnabled == false -> SignalHelp.LOCATION_OFF
        else -> SignalHelp.WAITING
    }

    /** Only used when no signal value is available; stale polling has its own explanation. */
    fun missingSignalHint(freshness: SignalFreshnessStatus, hasFineLocation: Boolean): String? = when {
        !SignalFreshness.canDisplay(freshness) -> null
        !hasFineLocation -> "Для данных о соте нужен доступ к точному местоположению. Его можно настроить в разделе «Настройки → Подготовка и доступы». Замеры работают и без него."
        else -> "Android пока не предоставил данные о сигнале. Проверьте местоположение телефона и дождитесь обновления; данные могут быть недоступны из-за ограничений устройства или сети."
    }
}
