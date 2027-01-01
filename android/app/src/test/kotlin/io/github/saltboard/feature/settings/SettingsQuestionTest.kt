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
import androidx.compose.ui.test.assert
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
import io.github.saltboard.data.repository.KeyChangeEffect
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
 * What Settings asks before it removes something, and the rows that ask, in every language:
 * TalkBack reads a row as one button, and on a small window with 200 % font the whole question and
 * both buttons can be reached.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class SettingsQuestionTest(language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain =
        RuleChain.outerRule(ShippedLanguageRule(language, "w320dp-h480dp")).around(compose)

    @Test
    fun aRowIsOneButtonWithItsTwoTexts() {
        val done = mutableListOf<String>()
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                ClearAndResetGroup(onClear = { done += "clear" }, onReset = { done += "reset" })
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
    fun everyWholeQuestionCanBeReadOnASmallWindow() {
        RuntimeEnvironment.setFontScale(2f)
        var question by mutableStateOf(SettingsQuestion.ReplaceKey)
        val done = mutableListOf<String>()
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                SettingsQuestionDialog(
                    question,
                    weightHidden = true,
                    joined = KeyChangeEffect.Wait,
                    onConfirm = { done += "$question" },
                    onDismiss = { done += "cancel" },
                )
            }
        }
        for (asked in SettingsQuestion.entries) {
            question = asked
            compose.waitForIdle()
            done.clear()
            compose.onNodeWithText(text(asked.title)).assertExists()
            val last = when (asked) {
                SettingsQuestion.Reset -> text(R.string.settings_reset_weight)
                SettingsQuestion.ReplaceKey -> joinedComeBack()
                else -> text(asked.text)
            }
            compose.onNodeWithText(last).performScrollTo().assertIsDisplayed()
            listOf(asked.confirm, R.string.action_cancel).forEach {
                compose.onNode(hasText(text(it)) and hasClickAction()).assertIsDisplayed()
                    .performClick()
            }
            assertEquals(listOf("$asked", "cancel"), done)
        }
    }

    @Test
    fun theWeightIsNamedOnlyWhileItIsHidden() {
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                SettingsQuestionDialog(
                    SettingsQuestion.Reset,
                    weightHidden = false,
                    joined = KeyChangeEffect.Wait,
                    onConfirm = {},
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText(text(R.string.settings_reset_text)).assertExists()
        compose.onNodeWithText(text(R.string.settings_reset_weight)).assertDoesNotExist()
    }

    /** It promises that they come back only when they do, and says nothing when none are joined. */
    @Test
    fun replacingTheKeySaysWhatHappensToTheJoinedSessions() {
        var joined by mutableStateOf(KeyChangeEffect.NoneJoined)
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                SettingsQuestionDialog(
                    SettingsQuestion.ReplaceKey,
                    weightHidden = false,
                    joined = joined,
                    onConfirm = {},
                    onDismiss = {},
                )
            }
        }
        val sentences = mapOf(
            KeyChangeEffect.Wait to joinedComeBack(),
            KeyChangeEffect.Deleted to text(R.string.settings_replace_key_joined_deleted),
        )
        for (effect in KeyChangeEffect.entries) {
            joined = effect
            compose.waitForIdle()
            sentences.forEach { (of, sentence) ->
                val node = compose.onNodeWithText(sentence)
                if (of == effect) node.assertExists() else node.assertDoesNotExist()
            }
        }
    }

    /** What a person may not expect from a new key, in the words of the page it changes. */
    @Test
    fun replacingTheKeyNamesThePictureAndWhereTheDataStays() {
        val question = text(R.string.settings_replace_key_text)
        listOf(text(R.string.settings_picture_title), "Garmin Connect").forEach {
            assertTrue("$it: $question", question.contains(it, ignoreCase = true))
        }
    }

    /** They are not in the list of what goes, and the question says until when they wait. */
    private fun joinedComeBack(): String {
        val days = Format.integer(SetAsideSessions.DAYS)
        return compose.activity.getString(R.string.settings_replace_key_joined, days)
            .also { assertTrue(it, days in it) }
    }

    private fun text(string: Int): String = compose.activity.getString(string)

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
