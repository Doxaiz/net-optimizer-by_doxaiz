package com.doxaiz.netoptimizer.core.traffic

import android.content.Context
import com.doxaiz.netoptimizer.core.net.CustomTarget
import com.doxaiz.netoptimizer.core.net.PingTarget

internal data class EndpointPreset(val name: String, val host: String, val port: Int)

/** A user-selected TCP endpoint; parsed locally and never silently substituted. */
internal object ComparisonEndpoint {
    const val DEFAULT_HOST = "yandex.ru"
    const val DEFAULT_PORT = "443"

    val PRESETS: List<EndpointPreset> = listOf(
        EndpointPreset("Яндекс", "yandex.ru", 443),
        EndpointPreset("Cloudflare", "1.1.1.1", 443),
        EndpointPreset("Google", "8.8.8.8", 443),
        EndpointPreset("Quad9", "9.9.9.9", 443)
    )

    fun parse(host: String, port: String): PingTarget? = CustomTarget.parse(host, port)

    fun label(target: PingTarget): String =
        (if (':' in target.host) "[${target.host}]" else target.host) + ":${target.port}"
}

/** Bounded, validated list of recently used TCP endpoints. */
internal object ComparisonEndpointHistory {
    const val MAX_RECENT = 6

    fun record(existing: List<PingTarget>, target: PingTarget): List<PingTarget> {
        val key = keyOf(target)
        return (listOf(target) + existing.filterNot { keyOf(it) == key }).take(MAX_RECENT)
    }

    fun encode(targets: List<PingTarget>): String =
        targets.take(MAX_RECENT).joinToString("\n") { "${it.host}\t${it.port}" }

    fun decode(raw: String?): List<PingTarget> {
        if (raw.isNullOrBlank()) return emptyList()
        val seen = HashSet<String>()
        val result = ArrayList<PingTarget>(MAX_RECENT)
        for (line in raw.lineSequence()) {
            val parts = line.split('\t')
            if (parts.size != 2) continue
            val parsed = ComparisonEndpoint.parse(parts[0], parts[1]) ?: continue
            if (seen.add(keyOf(parsed))) {
                result.add(parsed)
                if (result.size >= MAX_RECENT) break
            }
        }
        return result
    }

    private fun keyOf(target: PingTarget): String = "${target.host.lowercase()}:${target.port}"
}

internal class ComparisonEndpointStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("comparison_endpoint", Context.MODE_PRIVATE)

    fun recent(): List<PingTarget> = ComparisonEndpointHistory.decode(preferences.getString("recent", null))

    fun record(target: PingTarget): List<PingTarget> {
        val updated = ComparisonEndpointHistory.record(recent(), target)
        preferences.edit().putString("recent", ComparisonEndpointHistory.encode(updated)).apply()
        return updated
    }

    fun clearRecent() {
        preferences.edit().remove("recent").apply()
    }
}
