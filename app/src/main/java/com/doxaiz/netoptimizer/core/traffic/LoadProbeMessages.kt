package com.doxaiz.netoptimizer.core.traffic

import com.doxaiz.netoptimizer.core.net.PingResultValidity
import com.doxaiz.netoptimizer.core.net.PingStatus

/** A stopped or unavailable series is not evidence of failed connections. */
internal object LoadProbeMessages {
    const val BUSY = "Предыдущие проверки ещё завершаются. Подождите или перезапустите приложение."

    fun unsuccessful(status: PingStatus, validity: PingResultValidity, repeated: Boolean): String = when (status) {
        PingStatus.BUSY -> BUSY
        PingStatus.TIMED_OUT -> "Замер не завершился вовремя. Попробуйте позже."
        PingStatus.LOW_BATTERY -> "Замер остановлен: заряд ниже 20% или данные батареи недоступны."
        PingStatus.NO_CELLULAR, PingStatus.NETWORK_CHANGED -> "Мобильная сеть изменилась или недоступна. Начните сравнение заново."
        PingStatus.NETWORK_CHECK_UNAVAILABLE -> "Не удалось отследить мобильную сеть. Попробуйте ещё раз."
        PingStatus.RESOLUTION_FAILED -> "Не удалось определить адрес цели. Попробуйте ещё раз."
        PingStatus.COMPLETED -> if (validity == PingResultValidity.INVALID) {
            "Результат замера недостоверен. Попробуйте ещё раз."
        } else if (repeated) {
            "Повторный замер не удался: нужна серия из 6 попыток и не менее 4 успешных TCP-подключений."
        } else {
            "Исходный замер не удался: нужна серия из 6 попыток и не менее 4 успешных TCP-подключений."
        }
    }
}
