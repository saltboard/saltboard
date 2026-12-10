// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Settings → Language (docs/ux-i18n.md 1) on Robolectric: Android's resource resolution sets
 * `translation_machine_made` (English, also with another region or as the fallback of an unshipped
 * language: off; Polish, both Chinese scripts, Arabic: on), and the group shows the note only with
 * the flag, as text, and the report link always, as an action.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class TranslationGroupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun machineMade(): Boolean =
        RuntimeEnvironment.getApplication().resources.getBoolean(R.bool.translation_machine_made)

    private fun string(id: Int): String = RuntimeEnvironment.getApplication().getString(id)

    @Test
    @Config(qualifiers = "en")
    fun englishIsNotMachineMade() = assertFalse(machineMade())

    @Test
    @Config(qualifiers = "en-rDE")
    fun englishInGermanyIsNotMachineMade() = assertFalse(machineMade())

    @Test
    @Config(qualifiers = "ko-rKR")
    fun anUnshippedLanguageFallsBackToEnglish() = assertFalse(machineMade())

    @Test
    @Config(qualifiers = "pl")
    fun polishIsMachineMade() = assertTrue(machineMade())

    @Test
    @Config(qualifiers = "zh-rTW")
    fun traditionalChineseIsMachineMade() = assertTrue(machineMade())

    @Test
    @Config(qualifiers = "zh-rCN")
    fun simplifiedChineseIsMachineMade() = assertTrue(machineMade())

    @Test
    @Config(qualifiers = "ar")
    fun arabicIsMachineMade() = assertTrue(machineMade())

    @Test
    fun machineMadeShowsTheNoteAsTextAndTheLinkAsAnAction() {
        var reports = 0
        compose.setContent {
            MaterialTheme { TranslationGroup(machineMade = true, onReport = { reports++ }) }
        }
        compose.onNodeWithText(string(R.string.settings_translation_note))
            .assertExists()
            .assertHasNoClickAction()
        compose.onNodeWithText(string(R.string.settings_translation_note_hint)).assertExists()
        compose.onNodeWithText(string(R.string.settings_translation_report))
            .assertHasClickAction()
            .performClick()
        compose.onNodeWithText(string(R.string.settings_translation_report_hint)).assertExists()
        assertEquals(1, reports)
    }

    @Test
    fun aReviewedTranslationShowsOnlyTheLink() {
        compose.setContent {
            MaterialTheme { TranslationGroup(machineMade = false, onReport = {}) }
        }
        compose.onNodeWithText(string(R.string.settings_translation_note)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.settings_translation_report)).assertHasClickAction()
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishShowsPolishRows() {
        compose.setContent {
            MaterialTheme { TranslationGroup(machineMade = machineMade(), onReport = {}) }
        }
        compose.onNodeWithText("Przetłumaczone przez AI").assertExists()
        compose.onNodeWithText("Zgłoś błąd w tłumaczeniu").assertHasClickAction()
    }
}
