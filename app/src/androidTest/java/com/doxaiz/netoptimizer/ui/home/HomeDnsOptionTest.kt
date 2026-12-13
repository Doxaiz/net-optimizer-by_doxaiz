package com.doxaiz.netoptimizer.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeDnsOptionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun dnsIsAnExplicitChoiceAndCannotChangeDuringMeasurement() {
        var selected by mutableStateOf(false)
        var enabled by mutableStateOf(true)
        compose.setContent { HomeDnsOption(selected, enabled) { selected = it } }
        val toggle = compose.onNodeWithContentDescription("Сравнить DNS")
        toggle.assertIsOff().performClick().assertIsOn()
        compose.runOnIdle { enabled = false }
        toggle.assertIsNotEnabled()
        compose.onNodeWithText("Отдельные запросы к публичным DNS; настройки не меняются.").assertIsDisplayed()
    }

    @Test fun omittedDnsIsNotShownAsAFailedMeasurement() {
        compose.setContent { Column { HomeDnsResult(null, requested = false) } }
        compose.onNodeWithText("DNS: не проверяли.").assertIsDisplayed()
        compose.onNodeWithText("DNS: результата нет.").assertDoesNotExist()
    }
}
