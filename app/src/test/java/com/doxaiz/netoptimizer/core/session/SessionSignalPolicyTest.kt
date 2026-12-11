package com.doxaiz.netoptimizer.core.session

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionSignalPolicyTest {
    @Test fun acceptsOnlyRecentPollsFromCurrentForegroundVisit() {
        assertEquals("Оператор", SessionSignalPolicy.operatorAtSave("Оператор", 10_000, 8_000, 25_000))
        assertEquals("—", SessionSignalPolicy.operatorAtSave("Оператор", 10_000, 8_000, 25_001))
        assertEquals("—", SessionSignalPolicy.operatorAtSave("Оператор", 10_000, 10_001, 11_000))
        assertEquals("—", SessionSignalPolicy.operatorAtSave("Оператор", 10_000, 8_000, 9_999))
        assertEquals("—", SessionSignalPolicy.operatorAtSave("Оператор", null, 8_000, 11_000))
        assertEquals("—", SessionSignalPolicy.operatorAtSave("Оператор", 10_000, null, 11_000))
        assertEquals("—", SessionSignalPolicy.operatorAtSave("Оператор", 10_000, -1, 11_000))
        assertEquals("—", SessionSignalPolicy.operatorAtSave("  ", 10_000, 8_000, 11_000))
    }

    @Test fun handlesClockBoundariesWithoutOverflow() {
        assertEquals("—", SessionSignalPolicy.operatorAtSave("Оператор", 0, 0, Long.MAX_VALUE))
        assertEquals("Оператор", SessionSignalPolicy.operatorAtSave("Оператор", Long.MAX_VALUE, 0, Long.MAX_VALUE))
    }
}
