package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.data.SessionEntity
import org.junit.Assert.*
import org.junit.Test

class SessionHistorySearchTest {
    private fun record(id: Long, name: String, mode: String, operator: String, pinned: Boolean = false) =
        SessionEntity(id, name, 1, mode, 0, 10, 20, 0, -1.0, 0, 0, "", "", operator, "", pinned)

    private val sessions = listOf(record(1, "Вечер", "Игра", "Оператор А", true), record(2, "Утро", "Обычный", "Оператор Б"))

    @Test fun searchesNameModeAndOperatorWithoutReordering() {
        assertEquals(sessions, SessionHistorySearch.filter(sessions, "  "))
        assertEquals(listOf(sessions[0]), SessionHistorySearch.filter(sessions, " вечЕР "))
        assertEquals(listOf(sessions[0]), SessionHistorySearch.filter(sessions, "ИГРА"))
        assertEquals(listOf(sessions[1]), SessionHistorySearch.filter(sessions, "оператор б"))
        assertEquals(sessions, SessionHistorySearch.filter(sessions, "оператор"))
        assertTrue(SessionHistorySearch.filter(sessions, "нет такого").isEmpty())
    }

    @Test fun hiddenCountDoesNotLoseSelectionOrCountDeletedIds() {
        val visible = SessionHistorySearch.filter(sessions, "утро")
        assertEquals(1, SessionHistorySearch.hiddenSelectionCount(sessions, visible, listOf(1, 2, 1, 999)))
        assertEquals(0, SessionHistorySearch.hiddenSelectionCount(sessions, sessions, listOf(1, 2, 999)))
        assertEquals(2, SessionHistorySearch.hiddenSelectionCount(sessions, emptyList(), listOf(1, 2)))
    }
    @Test fun selectionIsOrderedBoundedAndReconciledOnlyAgainstRealHistory() {
        assertEquals(listOf(2L, 3L), SessionHistorySearch.toggleSelection(listOf(1, 2), 3))
        assertEquals(listOf(2L), SessionHistorySearch.toggleSelection(listOf(1, 2), 1))
        assertEquals(listOf(2L, 1L), SessionHistorySearch.reconcileSelection(sessions, listOf(999, 2, 2, 1)))
        assertEquals(emptyList<Long>(), SessionHistorySearch.reconcileSelection(emptyList(), listOf(1, 2)))
    }

}
