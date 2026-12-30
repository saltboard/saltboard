// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.devoptions

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.saltboard.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Developer options on Robolectric (#224): each switch is one toggleable TalkBack node with its
 * label, turning the options off asks to close them, and the health-data warning is always shown.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class DeveloperOptionsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int): String = RuntimeEnvironment.getApplication().getString(id)

    private var turnedOff = 0
    private val extended = mutableListOf<Boolean>()
    private var logs = 0

    private fun show(state: DeveloperOptionsUiState) {
        compose.setContent {
            MaterialTheme {
                DeveloperOptionsScreenContent(
                    state = state,
                    onBack = {},
                    onTurnOff = { turnedOff++ },
                    onExtendedChange = { extended += it },
                    onOpenLog = { logs++ },
                )
            }
        }
    }

    @Test
    fun switchesAreOneToggleEachAndAct() {
        show(DeveloperOptionsUiState(enabled = true, extended = false))
        val enabled =
            compose.onNode(isToggleable() and hasText(string(R.string.dev_options_switch)))
        enabled.assertIsOn()
        val extendedSwitch =
            compose.onNode(isToggleable() and hasText(string(R.string.dev_log_extended)))
        extendedSwitch.assertIsOff()

        extendedSwitch.performClick()
        enabled.performClick()
        compose.onNodeWithText(string(R.string.dev_log_title)).performClick()

        assertEquals(listOf(true), extended)
        assertEquals(1, turnedOff)
        assertEquals(1, logs)
    }

    @Test
    fun theHealthDataWarningIsAlwaysShown() {
        show(DeveloperOptionsUiState(enabled = true, extended = false))
        compose.onNodeWithText(string(R.string.dev_log_extended_warning))
            .performScrollTo()
            .assertExists()
        compose.onNodeWithText(string(R.string.dev_log_privacy_note))
            .performScrollTo()
            .assertExists()
    }
}
