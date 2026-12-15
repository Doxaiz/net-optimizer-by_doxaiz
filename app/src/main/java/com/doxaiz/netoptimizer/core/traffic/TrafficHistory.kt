package com.doxaiz.netoptimizer.core.traffic

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** One completed 10-second mobile-interface measurement stored locally. */
internal data class MobileLoadEntry(
    val timestampMs: Long,
    val durationMs: Long,
    val received: Long,
    val sent: Long
) {
    val rxPerSecond: Double get() = if (durationMs > 0) received.toDouble() * 1000.0 / durationMs else 0.0
    val txPerSecond: Double get() = if (durationMs > 0) sent.toDouble() * 1000.0 / durationMs else 0.0
}

/** One completed before/after TCP comparison stored locally. */
internal data class TcpComparisonEntry(
    val timestampMs: Long,
    val endpoint: String,
    val resolvedEndpoint: String,
    val beforeAvgMs: Int,
    val beforeJitterMs: Int,
    val afterAvgMs: Int,
    val afterJitterMs: Int,
    val deltaMs: Long
)

/** One completed speed & bufferbloat measurement stored locally. */
internal data class SpeedTestEntry(
    val timestampMs: Long,
    val downloadMbps: Double?,
    val uploadMbps: Double?,
    val bufferbloatMs: Int?
)

/** Pure codec and text exporter for local traffic measurement history. */
internal object TrafficHistoryCodec {
    const val MAX_ENTRIES = 20

    fun appendLoad(existing: List<MobileLoadEntry>, entry: MobileLoadEntry): List<MobileLoadEntry> =
        (listOf(entry) + existing).take(MAX_ENTRIES)

    fun appendTcp(existing: List<TcpComparisonEntry>, entry: TcpComparisonEntry): List<TcpComparisonEntry> =
        (listOf(entry) + existing).take(MAX_ENTRIES)

    fun appendSpeed(existing: List<SpeedTestEntry>, entry: SpeedTestEntry): List<SpeedTestEntry> =
        (listOf(entry) + existing).take(MAX_ENTRIES)

    fun encodeSpeed(entries: List<SpeedTestEntry>): String =
        entries.take(MAX_ENTRIES).joinToString("\n") { e ->
            listOf(
                e.timestampMs.toString(),
                e.downloadMbps?.let { String.format(Locale.US, "%.2f", it) } ?: "",
                e.uploadMbps?.let { String.format(Locale.US, "%.2f", it) } ?: "",
                e.bufferbloatMs?.toString() ?: ""
            ).joinToString("\t")
        }

    fun decodeSpeed(raw: String?): List<SpeedTestEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = ArrayList<SpeedTestEntry>(MAX_ENTRIES)
        for (line in raw.lineSequence()) {
            val parts = line.split('\t')
            if (parts.size != 4) continue
            val ts = parts[0].toLongOrNull() ?: continue
            if (ts <= 0) continue
            val down = parts[1].takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
            val up = parts[2].takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
            val bloat = parts[3].takeIf { it.isNotEmpty() }?.toIntOrNull()
            if (down == null && up == null && bloat == null) continue
            result.add(SpeedTestEntry(ts, down, up, bloat))
            if (result.size >= MAX_ENTRIES) break
        }
        return result
    }

    fun encodeLoads(entries: List<MobileLoadEntry>): String =
        entries.take(MAX_ENTRIES).joinToString("\n") { e ->
            "${e.timestampMs}\t${e.durationMs}\t${e.received}\t${e.sent}"
        }

    fun decodeLoads(raw: String?): List<MobileLoadEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = ArrayList<MobileLoadEntry>(MAX_ENTRIES)
        for (line in raw.lineSequence()) {
            val parts = line.split('\t')
            if (parts.size != 4) continue
            val ts = parts[0].toLongOrNull() ?: continue
            val dur = parts[1].toLongOrNull() ?: continue
            val rx = parts[2].toLongOrNull() ?: continue
            val tx = parts[3].toLongOrNull() ?: continue
            if (ts <= 0 || dur <= 0 || rx < 0 || tx < 0) continue
            result.add(MobileLoadEntry(ts, dur, rx, tx))
            if (result.size >= MAX_ENTRIES) break
        }
        return result
    }

    fun encodeTcp(entries: List<TcpComparisonEntry>): String =
        entries.take(MAX_ENTRIES).joinToString("\n") { e ->
            listOf(
                e.timestampMs.toString(),
                sanitize(e.endpoint),
                sanitize(e.resolvedEndpoint),
                e.beforeAvgMs.toString(),
                e.beforeJitterMs.toString(),
                e.afterAvgMs.toString(),
                e.afterJitterMs.toString(),
                e.deltaMs.toString()
            ).joinToString("\t")
        }

    fun decodeTcp(raw: String?): List<TcpComparisonEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = ArrayList<TcpComparisonEntry>(MAX_ENTRIES)
        for (line in raw.lineSequence()) {
            val parts = line.split('\t')
            if (parts.size != 8) continue
            val ts = parts[0].toLongOrNull() ?: continue
            val endpoint = parts[1].trim()
            val resolved = parts[2].trim()
            val beforeAvg = parts[3].toIntOrNull() ?: continue
            val beforeJit = parts[4].toIntOrNull() ?: continue
            val afterAvg = parts[5].toIntOrNull() ?: continue
            val afterJit = parts[6].toIntOrNull() ?: continue
            val delta = parts[7].toLongOrNull() ?: continue
            if (ts <= 0 || endpoint.isEmpty() || beforeAvg < 0 || beforeJit < 0 || afterAvg < 0 || afterJit < 0) continue
            result.add(TcpComparisonEntry(ts, endpoint, resolved, beforeAvg, beforeJit, afterAvg, afterJit, delta))
            if (result.size >= MAX_ENTRIES) break
        }
        return result
    }

    fun exportText(
        loads: List<MobileLoadEntry>,
        comparisons: List<TcpComparisonEntry>,
        timeZone: TimeZone = TimeZone.getDefault(),
        speeds: List<SpeedTestEntry> = emptyList()
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { this.timeZone = timeZone }
        val sb = StringBuilder()
        sb.appendLine("Net Optimizer — история замеров")
        sb.appendLine("Примечание: локальные наблюдения; разница не доказывает причину или улучшение сети.")
        if (loads.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Короткие замеры мобильного трафика (${loads.size}):")
            for (e in loads) {
                val ts = fmt.format(Date(e.timestampMs))
                val sec = e.durationMs / 1000
                sb.appendLine("- $ts | ${sec} с | ↓ ${formatBytesShort(e.received)} (${formatRateShort(e.rxPerSecond)}) | ↑ ${formatBytesShort(e.sent)} (${formatRateShort(e.txPerSecond)})")
            }
        }
        if (comparisons.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("TCP-сравнения задержки (${comparisons.size}):")
            for (e in comparisons) {
                val ts = fmt.format(Date(e.timestampMs))
                val sign = if (e.deltaMs > 0) "+" else ""
                val target = if (e.resolvedEndpoint.isNotEmpty() && e.resolvedEndpoint != e.endpoint) "${e.endpoint} (${e.resolvedEndpoint})" else e.endpoint
                sb.appendLine("- $ts | $target | до ${e.beforeAvgMs} мс (±${e.beforeJitterMs}) -> после ${e.afterAvgMs} мс (±${e.afterJitterMs}) | разница ${sign}${e.deltaMs} мс")
            }
        }
        if (speeds.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("Тесты скорости и буферблата (${speeds.size}):")
            for (e in speeds) {
                val ts = fmt.format(Date(e.timestampMs))
                val down = e.downloadMbps?.let { String.format(Locale.US, "%.1f Мбит/с", it) } ?: "—"
                val up = e.uploadMbps?.let { String.format(Locale.US, "%.1f Мбит/с", it) } ?: "—"
                val bloat = e.bufferbloatMs?.let { d -> " | буферблат ${if (d > 0) "+" else ""}${d} мс" } ?: ""
                sb.appendLine("- $ts | ↓ $down | ↑ $up$bloat")
            }
        }
        if (loads.isEmpty() && comparisons.isEmpty() && speeds.isEmpty()) {
            sb.appendLine()
            sb.appendLine("Записей пока нет.")
        }
        return sb.toString().trimEnd()
    }

    private fun sanitize(value: String): String =
        value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()

    private fun formatBytesShort(bytes: Long): String = when {
        bytes >= 1_048_576L -> String.format(Locale.US, "%.2f МБ", bytes / 1_048_576.0)
        bytes >= 1_024L -> String.format(Locale.US, "%.1f КБ", bytes / 1_024.0)
        else -> "$bytes Б"
    }

    private fun formatRateShort(bytesPerSec: Double): String = when {
        bytesPerSec >= 1_048_576.0 -> String.format(Locale.US, "%.2f МБ/с", bytesPerSec / 1_048_576.0)
        bytesPerSec >= 1_024.0 -> String.format(Locale.US, "%.1f КБ/с", bytesPerSec / 1_024.0)
        else -> String.format(Locale.US, "%.0f Б/с", bytesPerSec)
    }
}

internal class TrafficHistoryStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("traffic_history", Context.MODE_PRIVATE)

    fun loadEntries(): List<MobileLoadEntry> = TrafficHistoryCodec.decodeLoads(preferences.getString("loads", null))

    fun addLoadEntry(entry: MobileLoadEntry): List<MobileLoadEntry> {
        val updated = TrafficHistoryCodec.appendLoad(loadEntries(), entry)
        preferences.edit().putString("loads", TrafficHistoryCodec.encodeLoads(updated)).apply()
        return updated
    }

    fun tcpEntries(): List<TcpComparisonEntry> = TrafficHistoryCodec.decodeTcp(preferences.getString("tcp", null))

    fun addTcpEntry(entry: TcpComparisonEntry): List<TcpComparisonEntry> {
        val updated = TrafficHistoryCodec.appendTcp(tcpEntries(), entry)
        preferences.edit().putString("tcp", TrafficHistoryCodec.encodeTcp(updated)).apply()
        return updated
    }

    fun speedEntries(): List<SpeedTestEntry> = TrafficHistoryCodec.decodeSpeed(preferences.getString("speed", null))

    fun addSpeedEntry(entry: SpeedTestEntry): List<SpeedTestEntry> {
        val updated = TrafficHistoryCodec.appendSpeed(speedEntries(), entry)
        preferences.edit().putString("speed", TrafficHistoryCodec.encodeSpeed(updated)).apply()
        return updated
    }

    fun clearAll() {
        preferences.edit().remove("loads").remove("tcp").remove("speed").apply()
    }
}
