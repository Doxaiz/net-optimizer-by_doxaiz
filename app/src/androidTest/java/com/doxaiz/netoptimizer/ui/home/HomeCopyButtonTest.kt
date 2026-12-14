package com.doxaiz.netoptimizer.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.PingTarget
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeCopyButtonTest {
    @get:Rule val compose = createComposeRule()
    private val result = PingResult(PingTarget("Яндекс", "yandex.ru", 443, ""), 30, 2, 0, true, 6, 6, PingStatus.COMPLETED)

    @Test fun reportIsCopiedOnlyAfterAnExplicitClick() {
        var report: String? = null
        compose.setContent { Column { HomeCopyButton(result, 1_000, { report = it }, clock = { 2_000 }) } }
        compose.runOnIdle { assertNull(report) }
        compose.onNodeWithText("Скопировать результат").performClick()
        compose.onNodeWithText("Результат скопирован.").assertIsDisplayed()
        compose.runOnIdle { assertTrue(report!!.contains("Яндекс")); assertTrue(report!!.contains("6/6")) }
    }

    @Test fun systemErrorIsReportedAndInvalidResultCannotBeCopied() {
        compose.setContent { Column { HomeCopyButton(result, 0, { error("clipboard unavailable") }, clock = { 1 }) } }
        compose.onNodeWithText("Скопировать результат").performClick()
        compose.onNodeWithText("Не удалось скопировать результат.").assertIsDisplayed()
    }

    @Test fun incompleteMeasurementHasNoCopyButton() {
        compose.setContent { Column { HomeCopyButton(result.copy(status = PingStatus.TIMED_OUT), 0, { error("unexpected") }, clock = { 1 }) } }
        compose.onNodeWithText("Скопировать результат").assertDoesNotExist()
    }
}
