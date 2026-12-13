package com.doxaiz.netoptimizer.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeDnsDisplayTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tiedResultsAreShownWithoutAnArbitraryWinnerAtLargeFont() {
        val dns = HomeDnsSummary(12, listOf("Первый", "Второй"))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 2f)) {
                Column { HomeDnsResult(dns); HomeDnsMetric(dns) }
            }
        }
        compose.onNodeWithText("DNS: 2 DNS с одинаковой медианой · 12 мс, не подключён.").assertIsDisplayed()
        compose.onNodeWithText("2 DNS с одинаковой медианой · не подключён").assertIsDisplayed()
        compose.onNodeWithText("12 мс").assertIsDisplayed()
        compose.onNodeWithText("Первый · не подключён").assertDoesNotExist()
    }

    @Test fun missingResultRemainsUnknown() {
        compose.setContent { Column { HomeDnsResult(null); HomeDnsMetric(null) } }
        compose.onNodeWithText("DNS: результата нет.").assertIsDisplayed()
        compose.onNodeWithText("Нет замера").assertIsDisplayed()
        compose.onNodeWithText("—").assertIsDisplayed()
    }
    @Test fun busyDnsExplainsWhyNoResultIsAvailable() {
        compose.setContent { HomeDnsResult(null, busy = true) }
        compose.onNodeWithText("DNS: предыдущие проверки ещё завершаются.").assertIsDisplayed()
        compose.onNodeWithText("DNS: результата нет.").assertDoesNotExist()
    }

}
