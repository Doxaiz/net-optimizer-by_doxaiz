package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.data.SessionEntity

/** Filters saved history locally without changing order, selections, or exported records. */
internal object SessionHistorySearch {
    fun filter(sessions: List<SessionEntity>, query: String, pinnedOnly: Boolean = false): List<SessionEntity> {
        val term = query.trim()
        if (term.isEmpty() && !pinnedOnly) return sessions
        return sessions.filter {
            (!pinnedOnly || it.pinned) && (term.isEmpty() ||
                it.name.contains(term, ignoreCase = true) || it.mode.contains(term, ignoreCase = true) ||
                it.operator.contains(term, ignoreCase = true))
        }
    }

    /** Preserve selection order while dropping records absent from a successfully loaded snapshot. */
    fun reconcileSelection(sessions: List<SessionEntity>, selected: Collection<Long>): List<Long> {
        val existing = sessions.mapTo(HashSet()) { it.id }
        return selected.distinct().filter { it in existing }.takeLast(2)
    }

    fun toggleSelection(selected: List<Long>, id: Long): List<Long> =
        if (id in selected) selected.filterNot { it == id } else (selected + id).distinct().takeLast(2)

    /** Count only selected records that still exist but are hidden by the current filter. */
    fun hiddenSelectionCount(sessions: List<SessionEntity>, shown: List<SessionEntity>, selected: Collection<Long>): Int {
        val existing = sessions.mapTo(HashSet()) { it.id }
        val visible = shown.mapTo(HashSet()) { it.id }
        return selected.toSet().count { it in existing && it !in visible }
    }
}
