package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus

/** Wording for a real TCP test. A successful TCP handshake is not proof of full internet access. */
internal data class HomeCheckSummary(
    val headline: String,
    val explanation: String,
    val hasMeasurement: Boolean
)

internal fun homeCheckSummary(result: PingResult): HomeCheckSummary = when (result.status) {
    PingStatus.NO_CELLULAR -> HomeCheckSummary("Мобильная сеть недоступна", "Выберите мобильный интернет. При подключении через VPN проверка недоступна.", false)
    PingStatus.NETWORK_CHANGED -> HomeCheckSummary("Сеть изменилась", "Повторите проверку на мобильной сети.", false)
    PingStatus.NETWORK_CHECK_UNAVAILABLE -> HomeCheckSummary("Проверка сети недоступна", "Не удалось отследить мобильное подключение. Попробуйте ещё раз.", false)
    PingStatus.LOW_BATTERY -> HomeCheckSummary("Проверка приостановлена", "Нужен заряд не ниже 20% и доступные данные батареи.", false)
    PingStatus.RESOLUTION_FAILED -> HomeCheckSummary("Сайт не найден", "Не удалось определить адрес Яндекса. Проверьте подключение.", false)
    PingStatus.COMPLETED -> when {
        result.attemptsMade <= 0 || result.successfulAttempts !in 0..result.attemptsMade ||
            (result.successfulAttempts > 0 && result.avgMs < 0) ||
            (result.successfulAttempts == 0 && result.avgMs >= 0) ->
            HomeCheckSummary("Нет данных", "Результат проверки недостоверен. Повторите замер.", false)
        result.successfulAttempts == 0 ->
            HomeCheckSummary("Нет ответа", "Сайт не ответил на TCP-подключения. Попробуйте ещё раз.", false)
        else -> HomeCheckSummary("${result.avgMs} мс", "До сайта Яндекса на момент замера · ответов ${result.successfulAttempts}/${result.attemptsMade}. В играх может отличаться.", true)
    }
}
