// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import io.github.saltboard.core.ui.components.SegmentedGroup
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.talkBackText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Theme" in Settings, on a phone in the dark theme: the selected button is the stored choice,
 * whatever the configuration is, and TalkBack reads the setting with each choice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h914dp-night-mdpi",
    application = android.app.Application::class,
)
class ThemeRowTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val buttons = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    @Test
    fun theSelectedButtonIsTheStoredChoice() {
        var chosen by mutableStateOf(AppTheme.System)
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                SegmentedGroup { row { ThemeRow(chosen, { theme -> chosen = theme }, it) } }
            }
        }
        val choices = compose.onAllNodes(buttons)
        choices[0].assertIsSelected()
        for (theme in listOf(AppTheme.Light, AppTheme.Dark, AppTheme.System)) {
            choices[theme.ordinal].performClick()
            compose.waitForIdle()
            assertEquals(theme, chosen)
            choices[theme.ordinal].assertIsSelected()
        }
    }

    @Test
    fun talkBackReadsTheSettingWithEachChoice() {
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                SegmentedGroup {
                    row { ThemeRow(AppTheme.System, {}, it) }
                    row { ClockFormatRow(ClockFormat.System, {}, it) }
                }
            }
        }
        val read = compose.onAllNodes(buttons, useUnmergedTree = true).fetchSemanticsNodes()
        listOf("Theme, System", "Theme, Light", "Theme, Dark").zip(read).forEach { (text, node) ->
            node.assertReadsOnly(text)
        }
        val system = read[AppTheme.entries.size].talkBackText()
        assertTrue(system, system.startsWith("Time format, System, "))
    }
}
