package com.doxaiz.netoptimizer.ui.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SetupItemTest {
    @get:Rule val compose = createComposeRule()

    @Test fun optionalAccessCanBeConfiguredAndShowsWhenEnabled() {
        val ready = mutableStateOf(false)
        var presses = 0
        compose.setContent {
            Column { SetupItem("Сигнал и сота", "Для сигнала нужно местоположение.", ready.value) { presses++ } }
        }
        compose.onNodeWithText("Сигнал и сота").assertIsDisplayed()
        compose.onNodeWithText("Настроить").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, presses); ready.value = true }
        compose.onNodeWithText("Сигнал и сота · доступ есть").assertIsDisplayed()
        compose.onNodeWithText("Настроить").assertDoesNotExist()
    }
}
