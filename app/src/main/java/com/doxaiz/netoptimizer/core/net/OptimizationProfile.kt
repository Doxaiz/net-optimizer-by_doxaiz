package com.doxaiz.netoptimizer.core.net

import android.content.Context
import com.doxaiz.netoptimizer.core.dns.DnsServer
import com.doxaiz.netoptimizer.core.dns.PrivateDns
import com.doxaiz.netoptimizer.core.dns.PrivateDnsProvider
import com.doxaiz.netoptimizer.core.traffic.LoadComparison
import com.doxaiz.netoptimizer.core.traffic.LoadSample

/** User-selectable optimization profile for non-Shizuku operation. */
enum class OptimizationProfile(
    val label: String,
    val subtitle: String,
    val keepAliveProfile: KeepAliveProfile
) {
    GAMING(
        label = "Игры (пинг)",
        subtitle = "Keep-Alive каждые 3 с для удержания радиоканала + снижение фоновой нагрузки и подбор быстрого DNS.",
        keepAliveProfile = KeepAliveProfile.MAX
    ),
    SPEED(
        label = "Скорость",
        subtitle = "Освобождение канала от фоновых приложений (Data Saver + ручная остановка) и подбор быстрого DNS.",
        keepAliveProfile = KeepAliveProfile.BALANCE
    )
}

/** Maps a measured DNS benchmark server to its Android Private DNS (DoT) provider. */
object PrivateDnsRecommendation {
    fun fastest(results: List<DnsServer>): DnsServer? =
        results.filter { it.ms > 0 }.minByOrNull { it.ms }

    fun forServer(server: DnsServer): PrivateDnsProvider? = when (server.ip) {
        "77.88.8.8" -> PrivateDns.providers.firstOrNull { it.hostname == "common.dot.dns.yandex.net" }
        "1.1.1.1" -> PrivateDns.providers.firstOrNull { it.hostname == "one.one.one.one" }
        "94.140.14.14" -> PrivateDns.providers.firstOrNull { it.hostname == "dns.adguard-dns.com" }
        "8.8.8.8" -> PrivateDns.providers.firstOrNull { it.hostname == "dns.google" }
        "9.9.9.9" -> PrivateDns.providers.firstOrNull { it.hostname == "dns.quad9.net" }
        else -> null
    }
}

/** Concise before/after TCP latency summary for the Turbo card. */
internal object TurboSummary {
    fun format(before: LoadSample, after: LoadSample): String? {
        val delta = LoadComparison.delta(before, after) ?: return null
        val sign = if (delta > 0) "+" else ""
        val jitterDelta = after.jitterMs - before.jitterMs
        val jitterSign = if (jitterDelta > 0) "+" else ""
        return "Задержка: ${before.averageMs} → ${after.averageMs} мс (${sign}${delta} мс) · джиттер: ${before.jitterMs} → ${after.jitterMs} мс (${jitterSign}${jitterDelta} мс)"
    }
}

/** Actionable Russian summary for a completed speed & loaded-latency (bufferbloat) test. */
internal object SpeedAdvice {
    fun summarize(result: SpeedResult): String = when (result.status) {
        SpeedStatus.NO_CELLULAR -> "Подключите мобильный интернет для теста скорости."
        SpeedStatus.NETWORK_CHANGED -> "Сеть изменилась во время теста. Повторите замер."
        SpeedStatus.LOW_BATTERY -> "Заряд ниже 20%: тест скорости приостановлен."
        SpeedStatus.COMPLETED -> {
            val down = result.downloadMbps?.let { String.format(java.util.Locale.US, "%.1f Мбит/с", it) } ?: "—"
            val up = result.uploadMbps?.let { String.format(java.util.Locale.US, "%.1f Мбит/с", it) } ?: "—"
            val bloat = result.downloadLatency?.differenceMs?.let { diff ->
                val sign = if (diff > 0) "+" else ""
                " · буферблат: ${sign}${diff} мс"
            } ?: ""
            val tip = when {
                (result.downloadLatency?.differenceMs ?: 0) >= 40 ->
                    "\nСовет: задержка заметно растёт под нагрузкой — включите «Экономию трафика» и уберите фоновые загрузки."
                result.downloadMbps != null && result.downloadMbps < 5.0 ->
                    "\nСовет: низкая скорость загрузки — остановите фоновые приложения или проверьте уровень сигнала."
                result.downloadMbps == null && result.uploadMbps == null ->
                    "\nНе удалось завершить передачу. Проверьте стабильность мобильной сети."
                else ->
                    "\nКанал стабилен. Для игр можно оставить Keep-Alive и быстрый Private DNS."
            }
            "↓ $down · ↑ $up$bloat$tip"
        }
    }
}

internal object OptimizationProfileCodec {
    fun encode(profile: OptimizationProfile): String = profile.name
    fun decode(raw: String?): OptimizationProfile =
        OptimizationProfile.entries.firstOrNull { it.name == raw } ?: OptimizationProfile.GAMING
}

internal class OptimizationProfileStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("optimization_profile", Context.MODE_PRIVATE)

    fun current(): OptimizationProfile = OptimizationProfileCodec.decode(preferences.getString("profile", null))

    fun save(profile: OptimizationProfile) {
        preferences.edit().putString("profile", OptimizationProfileCodec.encode(profile)).apply()
    }
}
