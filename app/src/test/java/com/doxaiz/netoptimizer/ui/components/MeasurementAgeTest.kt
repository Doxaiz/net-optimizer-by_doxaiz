package com.doxaiz.netoptimizer.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class MeasurementAgeTest {
    @Test fun elapsedTimeHasClearBoundaries() {
        assertEquals("Проверка завершена менее минуты назад. Условия сети могли измениться.", MeasurementAge.label(1_000, 60_999))
        assertEquals("Проверка завершена 1 мин назад. Условия сети могли измениться.", MeasurementAge.label(1_000, 61_000))
        assertEquals("Проверка завершена 59 мин назад. Условия сети могли измениться.", MeasurementAge.label(1_000, 3_600_999))
        assertEquals("Проверка завершена 1 ч назад. Условия сети могли измениться.", MeasurementAge.label(1_000, 3_601_000))
        assertEquals("Проверка завершена 2 ч назад. Условия сети могли измениться.", MeasurementAge.label(1_000, 7_201_000))
    }

    @Test fun missingInvalidAndFutureTimeIsNotPresentedAsFresh() {
        val unknown = "Время проверки неизвестно. Условия сети могли измениться."
        assertEquals(unknown, MeasurementAge.label(null, 1_000))
        assertEquals(unknown, MeasurementAge.label(-1, 1_000))
        assertEquals(unknown, MeasurementAge.label(1_001, 1_000))
        assertEquals(unknown, MeasurementAge.label(0, -1))
    }
}
