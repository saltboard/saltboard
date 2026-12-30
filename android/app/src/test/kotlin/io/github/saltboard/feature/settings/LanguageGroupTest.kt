// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.AnnotatedString
import io.github.saltboard.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Settings → Language (docs/ux-i18n.md 1, 1.1) on Robolectric: the App language row (an action on
 * Android 13+, text with the Android 13 note on Android 12), then in every language the AI note,
 * as text, and the report link, as an action: "Written with AI" in English, "Translated with AI"
 * in a translation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class LanguageGroupTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int): String = RuntimeEnvironment.getApplication().getString(id)

    /** The group with the current choice "Automatic (English)". */
    private fun show(
        canChoose: Boolean = true,
        onOpenLanguage: () -> Unit = {},
        onReport: () -> Unit = {},
    ) = compose.setContent {
        MaterialTheme {
            LanguageGroup(
                current = AnnotatedString(AUTOMATIC),
                canChoose = canChoose,
                onOpenLanguage = onOpenLanguage,
                onReport = onReport,
            )
        }
    }

    @Test
    fun theAppLanguageRowOpensThePicker() {
        var opened = 0
        show(onOpenLanguage = { opened++ })
        compose.onNodeWithText(string(R.string.settings_app_language))
            .assertHasClickAction()
            .performClick()
        compose.onNodeWithText(AUTOMATIC).assertExists()
        assertEquals(1, opened)
    }

    @Test
    fun android12ShowsTheChoiceAsTextWithTheNote() {
        show(canChoose = false)
        compose.onNodeWithText(string(R.string.settings_app_language), useUnmergedTree = true)
            .assertExists()
        compose.onNode(hasText(AUTOMATIC, substring = true)).assertHasNoClickAction()
        compose.onNodeWithText("Choosing a language needs Android 13 or later.", substring = true)
            .assertExists()
    }

    @Test
    fun theNoteIsTextAndTheLinkAnAction() {
        var reports = 0
        show(onReport = { reports++ })
        compose.onNodeWithText(string(R.string.settings_ai_note))
            .assertExists()
            .assertHasNoClickAction()
        compose.onNodeWithText(string(R.string.settings_ai_note_hint)).assertExists()
        compose.onNodeWithText(string(R.string.settings_report_mistake))
            .assertHasClickAction()
            .performClick()
        compose.onNodeWithText(string(R.string.settings_report_mistake_hint)).assertExists()
        assertEquals(1, reports)
    }

    @Test
    fun englishShowsTheNoteWithoutClaimingATranslation() {
        show()
        compose.onNodeWithText("Written with AI").assertHasNoClickAction()
        compose.onNodeWithText("AI can make mistakes, so some words may be wrong.").assertExists()
        compose.onNodeWithText("Report a text mistake").assertHasClickAction()
        compose.onNodeWithText("Translated with AI").assertDoesNotExist()
    }

    @Test
    fun android12ShowsTheNoteAndTheLinkToo() {
        show(canChoose = false)
        compose.onNodeWithText("Written with AI").assertExists()
        compose.onNodeWithText("Report a text mistake").assertHasClickAction()
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishShowsPolishRows() {
        show()
        compose.onNodeWithText("Język aplikacji").assertHasClickAction()
        compose.onNodeWithText("Przetłumaczone przez AI").assertExists()
        compose.onNodeWithText(
            "AI może popełniać błędy, więc niektóre słowa mogą być niepoprawne.",
        ).assertExists()
        compose.onNodeWithText("Zgłoś błąd w tłumaczeniu").assertHasClickAction()
    }

    private companion object {
        const val AUTOMATIC = "Automatic (English)"
    }
}
