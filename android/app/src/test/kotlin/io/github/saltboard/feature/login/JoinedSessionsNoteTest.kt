// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.login

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.repository.SetAsideSessions
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.shippedLanguages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Login's note on joined sessions that wait for their account, in every language on a small window
 * with 200 % font: it says for how long, and removing them asks first.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class JoinedSessionsNoteTest(language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain =
        RuleChain.outerRule(ShippedLanguageRule(language, "w320dp-h480dp")).around(compose)

    @Test
    fun theNoteSaysHowLongAndRemovingAsksFirst() {
        RuntimeEnvironment.setFontScale(2f)
        var removed = 0
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    JoinedSessionsNote(onRemove = { removed++ })
                }
            }
        }
        val days = Format.integer(SetAsideSessions.DAYS)
        val note = compose.activity.getString(R.string.login_joined_note, days)
        assertTrue(note, days in note)
        compose.onNodeWithText(note).assertExists()

        ask()
        answer(R.string.action_cancel)
        assertEquals("cancelled", 0, removed)
        ask()
        answer(R.string.login_joined_remove_confirm)
        assertEquals(1, removed)
        compose.onNodeWithText(text(R.string.login_joined_remove_title)).assertDoesNotExist()
    }

    private fun ask() {
        compose.onNode(hasText(text(R.string.login_joined_remove)) and hasClickAction())
            .performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText(text(R.string.login_joined_remove_title)).assertExists()
        compose.onNodeWithText(text(R.string.login_joined_remove_text))
            .performScrollTo().assertIsDisplayed()
    }

    private fun answer(button: Int) =
        compose.onNode(hasText(text(button)) and hasClickAction()).assertIsDisplayed()
            .performClick()

    private fun text(string: Int): String = compose.activity.getString(string)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
