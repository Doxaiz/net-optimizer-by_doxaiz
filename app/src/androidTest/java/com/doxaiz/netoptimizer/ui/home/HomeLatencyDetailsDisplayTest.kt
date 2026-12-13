package com.doxaiz.netoptimizer.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.net.PingResult
import com.doxaiz.netoptimizer.core.net.PingStatus
import com.doxaiz.netoptimizer.core.net.PingTarget
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeLatencyDetailsDisplayTest {
    @get:Rule val compose = createComposeRule()
    private val partial = PingResult(PingTarget("Тест", "example.com", 443, ""), 30, 8, 50, true, 6, 3,
        PingStatus.COMPLETED, medianMs = 25, maximumMs = 60)

    @Test fun largeFontShowsHonestPartialAndDetailedResults() {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                Column { HomeLatencyDetailsContent(partial, expanded = true) }
            }
        }
        compose.onNodeWithText("Ответили не все TCP-попытки; это не потеря пакетов.").assertIsDisplayed()
        compose.onNodeWithText("Медиана: 25 мс · максимум: 60 мс.").assertIsDisplayed()
        compose.onNodeWithText("Разница соседних успешных ответов: в среднем 8 мс.").assertIsDisplayed()
    }

    @Test fun collapsedResultKeepsImportantWarningButHidesDetails() {
        compose.setContent { HomeLatencyDetailsContent(partial, expanded = false) }
        compose.onNodeWithText("Ответили не все TCP-попытки; это не потеря пакетов.").assertIsDisplayed()
        compose.onNodeWithText("Медиана: 25 мс · максимум: 60 мс.").assertDoesNotExist()
    }

    @Test fun invalidResultsShowNoMetrics() {
        compose.setContent { HomeLatencyDetailsContent(partial.copy(status = PingStatus.TIMED_OUT), expanded = true) }
        compose.onNodeWithText("Медиана: 25 мс · максимум: 60 мс.").assertDoesNotExist()
        compose.onNodeWithText("Ответили не все TCP-попытки; это не потеря пакетов.").assertDoesNotExist()
    }
}
