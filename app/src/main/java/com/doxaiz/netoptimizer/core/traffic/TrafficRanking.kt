package com.doxaiz.netoptimizer.core.traffic

/** Historical ranking is descriptive, never a claim of current activity or causation. */
internal enum class TrafficSort { TOTAL, RECEIVED, SENT, OUTSIDE_FOREGROUND }

/** Aggregate only displayed UID rows; invalid or overflowed input is unknown, not zero. */
internal data class VisibleTrafficTotals(val count: Int, val received: Long, val sent: Long)

internal object TrafficRanking {
    fun visibleTotals(apps: List<AppTraffic>): VisibleTrafficTotals? {
        var received = 0L
        var sent = 0L
        for (app in apps) {
            if (app.rxBytes < 0 || app.txBytes < 0 || app.rxBytes == Long.MAX_VALUE || app.txBytes == Long.MAX_VALUE ||
                received >= Long.MAX_VALUE - app.rxBytes || sent >= Long.MAX_VALUE - app.txBytes) return null
            received += app.rxBytes
            sent += app.txBytes
        }
        return VisibleTrafficTotals(apps.size, received, sent)
    }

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
        if (selectedPackages.isEmpty()) return 0
        // Track only selected packages instead of allocating every package in
        // a potentially large history. Shared UIDs remain visible by any match.
        val hidden = selectedPackages.toMutableSet()
        for (app in visible) {
            for (packageName in app.packageNames) hidden.remove(packageName)
            if (hidden.isEmpty()) return 0
        }
        return hidden.size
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
