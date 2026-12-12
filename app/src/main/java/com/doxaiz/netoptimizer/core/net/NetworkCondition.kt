package com.doxaiz.netoptimizer.core.net

/**
 * Conditions reported by Android's NetworkCapabilities for the active cellular network.
 *
 * These flags describe what the system last observed. They are not a speed test and do not
 * measure interference from other apps: a validated, non-congested network can still be slow
 * for reasons Android does not report.
 */
data class NetworkConditions(
    val validated: Boolean,
    val captivePortal: Boolean,
    val notCongested: Boolean,
    val notSuspended: Boolean,
    val notRoaming: Boolean,
    val temporarilyUnmetered: Boolean,
    val metered: Boolean,
    val downstreamKbps: Int,
    val upstreamKbps: Int
)

/** A capability snapshot belongs to one network handle and one monotonic observation time. */
internal data class NetworkConditionSnapshot(
    val networkHandle: Long,
    val conditions: NetworkConditions,
    val observedAtElapsedMs: Long
)

/** A snapshot is an observation, not a continuous guarantee of connectivity. */
internal fun NetworkConditionSnapshot?.isFresh(nowElapsedMs: Long): Boolean {
    val observed = this?.observedAtElapsedMs ?: return false
    return observed >= 0 && nowElapsedMs >= observed && nowElapsedMs - observed <= MAX_CONDITION_SNAPSHOT_AGE_MS
}

internal enum class NetworkConditionLevel { GOOD, CAUTION, UNUSABLE }

/**
 * Null means the conditions cannot be attributed to a recent observation after the sample.
 * Even a fresh snapshot does not prove conditions stayed unchanged during either sample.
 */
internal fun NetworkConditionSnapshot?.reliableFor(networkHandle: Long, sampleEndMs: Long, nowElapsedMs: Long): Boolean? {
    if (this == null || this.networkHandle != networkHandle || sampleEndMs < 0 ||
        observedAtElapsedMs < sampleEndMs || !isFresh(nowElapsedMs)) return null
    return NetworkConditionPolicy.verdict(conditions).level != NetworkConditionLevel.UNUSABLE
}

internal const val MAX_CONDITION_SNAPSHOT_AGE_MS = 10_000L

internal data class NetworkConditionVerdict(
    val level: NetworkConditionLevel,
    val headline: String,
    val details: List<String>
)

/**
 * Only documented capabilities are interpreted; unknown bandwidth values are never
 * presented as a measurement. Android documents VALIDATED as the nearest signal that a
 * network provides actual internet access, and NOT_CONGESTED / NOT_SUSPENDED as temporary
 * hints that can change at any moment.
 */
internal object NetworkConditionPolicy {
    const val UNSPECIFIED_BANDWIDTH = 0

    fun verdict(c: NetworkConditions): NetworkConditionVerdict {
        val details = mutableListOf<String>()
        if (!c.validated) {
            details += "Android не подтвердил доступ в интернет. Возможны сбой проверки или вход в сеть."
        }
        if (c.captivePortal) {
            details += "Android обнаружил страницу входа в сеть. До входа часть запросов может не работать."
        }
        if (!c.notSuspended) {
            details += "Android сообщает, что сеть временно приостановлена. Данные могут не передаваться."
        }
        if (!c.notCongested) {
            details += "Android отмечает возможную перегрузку. Загрузка канала и причина не измерялись."
        }
        if (!c.notRoaming) {
            details += "Роуминг: тариф и условия могут отличаться."
        }
        if (c.temporarilyUnmetered && c.metered) {
            details += "Android сообщает о временном безлимите. Статус может измениться."
        }
        details += bandwidthText(c)

        val level = when {
            c.captivePortal || !c.validated || !c.notSuspended -> NetworkConditionLevel.UNUSABLE
            !c.notCongested || !c.notRoaming || (c.temporarilyUnmetered && c.metered) -> NetworkConditionLevel.CAUTION
            else -> NetworkConditionLevel.GOOD
        }
        val headline = when (level) {
            NetworkConditionLevel.UNUSABLE -> "Проверьте подключение перед замером."
            NetworkConditionLevel.CAUTION -> "Есть особенности сети. Проверьте детали."
            NetworkConditionLevel.GOOD -> "Android не сообщает об ограничениях сети."
        }
        return NetworkConditionVerdict(level, headline, details)
    }

    /** Android reports 0 for "unspecified", so it must never be shown as 0 kbps. */
    private fun bandwidthText(c: NetworkConditions): String {
        val down = c.downstreamKbps.takeIf { it > UNSPECIFIED_BANDWIDTH }
        val up = c.upstreamKbps.takeIf { it > UNSPECIFIED_BANDWIDTH }
        return when {
            down != null && up != null ->
                "Оценка полосы Android: ↓ ${down} кбит/с · ↑ ${up} кбит/с. Это не измеренная скорость."
            down != null || up != null -> {
                val only = if (down != null) "↓ ${down} кбит/с" else "↑ ${up} кбит/с"
                "Оценка полосы Android: $only. Для второго направления данных нет."
            }
            else -> "Оценка полосы Android недоступна. Это не нулевая скорость."
        }
    }
}
