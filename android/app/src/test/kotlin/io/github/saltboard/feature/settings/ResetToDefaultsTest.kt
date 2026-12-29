// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.SegmentedGroup
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.shippedLanguages
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The rows and the question of "Reset to defaults" in every language: TalkBack reads a row as one
 * button, and on a small window with 200 % font the whole question and both buttons can be reached.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ResetToDefaultsTest(language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain =
        RuleChain.outerRule(ShippedLanguageRule(language, "w320dp-h480dp")).around(compose)

    @Test
    fun aRowIsOneButtonWithItsTwoTexts() {
        val done = mutableListOf<String>()
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                SegmentedGroup {
                    row { shapes ->
                        StoredDataRow(
                            R.string.settings_clear_cache,
                            R.string.settings_clear_cache_hint,
                            shapes,
                        ) { done += "clear" }
                    }
                    row { shapes -> ResetRow(shapes) { done += "reset" } }
                }
            }
        }
        val rows = listOf(
            R.string.settings_clear_cache to R.string.settings_clear_cache_hint,
            R.string.settings_reset to R.string.settings_reset_hint,
        )
        rows.forEach { (title, hint) ->
            compose.onNode(hasText(text(title)) and hasText(text(hint)) and hasClickAction())
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .performClick()
        }
        assertEquals(listOf("clear", "reset"), done)
    }

    @Test
    fun theWholeQuestionCanBeReadOnASmallWindow() {
        RuntimeEnvironment.setFontScale(2f)
        val done = mutableListOf<String>()
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                ResetDialog(
                    weightHidden = true,
                    onReset = { done += "reset" },
                    onDismiss = { done += "cancel" },
                )
            }
        }
        compose.onNodeWithText(text(R.string.settings_reset_weight)).performScrollTo()
            .assertIsDisplayed()
        listOf(R.string.settings_reset_confirm, R.string.action_cancel).forEach {
            compose.onNode(hasText(text(it)) and hasClickAction()).assertIsDisplayed()
                .performClick()
        }
        assertEquals(listOf("reset", "cancel"), done)
    }

    @Test
    fun theWeightIsNamedOnlyWhileItIsHidden() {
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                ResetDialog(weightHidden = false, onReset = {}, onDismiss = {})
            }
        }
        compose.onNodeWithText(text(R.string.settings_reset_text)).assertExists()
        compose.onNodeWithText(text(R.string.settings_reset_weight)).assertDoesNotExist()
    }

    private fun text(string: Int): String = compose.activity.getString(string)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
