package com.doxaiz.netoptimizer.ui.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.doxaiz.netoptimizer.core.cellular.SignalFreshnessStatus
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SignalMissingGuidanceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun missingPermissionOffersNavigationToSettings() {
        var opened = false
        compose.setContent {
            Column { SignalMissingGuidance(SignalFreshnessStatus.UNKNOWN_MODEM_TIME, false) { opened = true } }
        }
        compose.onNodeWithText("Открыть настройки приложения").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(opened) }
    }

    @Test fun permissionGrantedDoesNotOfferPermissionShortcut() {
        compose.setContent {
            Column { SignalMissingGuidance(SignalFreshnessStatus.UNKNOWN_MODEM_TIME, true) {} }
        }
        compose.onNodeWithText("Открыть настройки приложения").assertDoesNotExist()
    }

    @Test fun stalePollingDoesNotGuessThePermissionState() {
        compose.setContent {
            Column { SignalMissingGuidance(SignalFreshnessStatus.STALE_POLL, false) {} }
        }
        compose.onNodeWithText("Открыть настройки приложения").assertDoesNotExist()
    }
}
