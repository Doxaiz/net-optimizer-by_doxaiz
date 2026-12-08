package com.doxaiz.netoptimizer.core.traffic

/** Historical ranking is descriptive, never a claim of current activity or causation. */
internal enum class TrafficSort { TOTAL, RECEIVED, SENT, OUTSIDE_FOREGROUND }

internal object TrafficRanking {
    /** Local history filter. Shared UID rows match any of their package names. */
    fun search(apps: List<AppTraffic>, query: String): List<AppTraffic> {
        val term = query.trim()
        if (term.isEmpty()) return apps
        return apps.filter { app ->
            app.label.contains(term, ignoreCase = true) ||
                app.packageNames.any { it.contains(term, ignoreCase = true) }
        }
    }

    /** A filter must not silently hide apps selected for a later destructive action. */
    fun hiddenSelectionCount(selectedPackages: Set<String>, visible: List<AppTraffic>): Int {
        val visiblePackages = visible.flatMap { it.packageNames }.toSet()
        return selectedPackages.count { it !in visiblePackages }
    }

    fun sort(apps: List<AppTraffic>, order: TrafficSort): List<AppTraffic> = when (order) {
        TrafficSort.TOTAL -> apps.sortedWith(compareByDescending<AppTraffic> { it.totalBytes }.thenBy { it.uid })
        TrafficSort.RECEIVED -> apps.sortedWith(compareByDescending<AppTraffic> { it.rxBytes }.thenBy { it.uid })
        TrafficSort.SENT -> apps.sortedWith(compareByDescending<AppTraffic> { it.txBytes }.thenBy { it.uid })
        TrafficSort.OUTSIDE_FOREGROUND -> apps.sortedWith(
            compareByDescending<AppTraffic> { it.outsideForegroundBytes != null }
                .thenByDescending { it.outsideForegroundBytes ?: 0L }
                .thenByDescending { it.totalBytes }
                .thenBy { it.uid }
        )
    }
}
