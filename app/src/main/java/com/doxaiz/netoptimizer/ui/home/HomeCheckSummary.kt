package com.doxaiz.netoptimizer.ui.home

import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.PingResultValidity
import com.doxaiz.netoptimizer.core.net.validity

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
    PingStatus.TIMED_OUT -> HomeCheckSummary("Проверка не завершилась", "Истекло время ожидания. Попробуйте позже.", false)
    PingStatus.BUSY -> HomeCheckSummary("Проверки ещё завершаются", "Подождите или перезапустите приложение.", false)
    PingStatus.LOW_BATTERY -> HomeCheckSummary("Проверка приостановлена", "Нужен заряд не ниже 20% и доступные данные батареи.", false)
    PingStatus.RESOLUTION_FAILED -> HomeCheckSummary("Адрес не определён", "Не удалось определить адрес сайта «${result.target.name}». Проверьте подключение.", false)
    PingStatus.COMPLETED -> when (result.validity()) {
        PingResultValidity.INVALID ->
            HomeCheckSummary("Нет данных", "Результат проверки недостоверен. Повторите замер.", false)
        PingResultValidity.NO_RESPONSE ->
            HomeCheckSummary("Нет ответа", "Сайт не ответил на TCP-подключения. Это не доказывает отсутствие интернета.", false)
        PingResultValidity.MEASURED -> HomeCheckSummary("${result.avgMs} мс", "TCP до сайта «${result.target.name}» · ответов ${result.successfulAttempts}/${result.attemptsMade}. В играх может отличаться.", true)
    }
}
