package com.doxaiz.netoptimizer.core.session

import com.doxaiz.netoptimizer.core.data.SessionEntity

fun main() {
    fun record(id: Long, name: String, mode: String, operator: String) =
        SessionEntity(id, name, id, mode, 0, 20, 40, 0, -1.0, 0, 0, "", "", operator, "", false)
    val sessions = listOf(record(1, "Вечер", "Игра", "Оператор А"), record(2, "Утро", "Обычный", "Оператор Б"))
    check(SessionHistorySearch.filter(sessions, "  ") == sessions)
    check(SessionHistorySearch.filter(sessions, " вечЕР ") == listOf(sessions[0]))
    check(SessionHistorySearch.filter(sessions, "ИГРА") == listOf(sessions[0]))
    check(SessionHistorySearch.filter(sessions, "оператор б") == listOf(sessions[1]))
    val pinned = listOf(sessions[0].copy(pinned = true), sessions[1])
    check(SessionHistorySearch.filter(pinned, "", true) == listOf(pinned[0]))
    check(SessionHistorySearch.filter(pinned, "оператор", true) == listOf(pinned[0]))
    check(SessionHistorySearch.filter(pinned, "утро", true).isEmpty())
    check(SessionHistorySearch.hiddenSelectionCount(pinned, SessionHistorySearch.filter(pinned, "", true), listOf(1, 2)) == 1)
    check(SessionHistorySearch.filter(pinned, "", false) == pinned)
    val filtered = SessionHistorySearch.filter(sessions, "утро")
    check(SessionHistorySearch.hiddenSelectionCount(sessions, filtered, listOf(1, 2, 1, 999)) == 1)
    check(SessionHistorySearch.toggleSelection(listOf(1, 2), 3) == listOf(2L, 3L))
    check(SessionHistorySearch.toggleSelection(listOf(1, 2), 1) == listOf(2L))
    check(SessionHistorySearch.reconcileSelection(sessions, listOf(999, 2, 2, 1)) == listOf(2L, 1L))
    val huge = List(100_000) { record(it.toLong(), "Сессия $it", "Игра", "A") }
    check(SessionHistorySearch.filter(huge, "Сессия 99999").single().id == 99_999L)
    check(SessionHistorySearch.hiddenSelectionCount(huge, emptyList(), listOf(0, 99_999, -1)) == 2)
    println("Session search: local search and pinned filter, order, hidden selections and 100,000 synthetic records checked")
}
