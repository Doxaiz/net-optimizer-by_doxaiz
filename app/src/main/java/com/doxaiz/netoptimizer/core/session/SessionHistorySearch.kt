package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.data.SessionEntity

/** Filters saved history locally without changing order, selections, or exported records. */
internal object SessionHistorySearch {
    fun filter(sessions: List<SessionEntity>, query: String): List<SessionEntity> {
        val term = query.trim()
        if (term.isEmpty()) return sessions
        return sessions.filter {
            it.name.contains(term, ignoreCase = true) || it.mode.contains(term, ignoreCase = true) ||
                it.operator.contains(term, ignoreCase = true)
        }
    }

    /** Count only selected records that still exist but are hidden by the current filter. */
    fun hiddenSelectionCount(sessions: List<SessionEntity>, shown: List<SessionEntity>, selected: Collection<Long>): Int {
        val existing = sessions.mapTo(HashSet()) { it.id }
        val visible = shown.mapTo(HashSet()) { it.id }
        return selected.toSet().count { it in existing && it !in visible }
    }
}
