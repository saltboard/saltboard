// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.testing.FakeAppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The language picker (docs/ux-i18n.md 1.1) on Robolectric with [FakeAppLanguage]: Automatic
 * first, then every shipped language in its own name and the fixed order, as one radio list with
 * one selected row; names tagged with their locale for TalkBack; a tap sets the language once.
 *
 * Robolectric's `LocaleManager` shadow stores the per-app language but does not recreate the
 * activity (`AppLanguageTest` covers the platform round trip), so the Arabic layout is checked
 * the way the platform delivers it after the switch: the picker in an `ar` configuration, where
 * every row starts at the right edge.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [31],
    qualifiers = "en-w400dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class LanguagePickerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int): String = RuntimeEnvironment.getApplication().getString(id)

    private val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    private fun show(language: FakeAppLanguage = FakeAppLanguage()) = compose.setContent {
        MaterialTheme { LanguagePickerScreen(language, onBack = {}) }
    }

    /** The texts of the radio rows, top to bottom, without the bidi isolates. */
    private fun rows(): List<String> = compose.onAllNodes(radio).fetchSemanticsNodes().map { node ->
        Bidi.strip(node.config[SemanticsProperties.Text].joinToString(" ") { it.text })
    }

    @Test
    fun automaticFirstThenEveryLanguageInItsOwnNameAndOrder() {
        show()
        val expected = listOf(
            "Automatic (English) ${string(R.string.settings_language_automatic_hint)}",
            "Bahasa Indonesia",
            "Deutsch",
            "English",
            "Español",
            "Français",
            "Italiano",
            "Nederlands",
            "Polski",
            "Português (Brasil)",
            "Português (Portugal)",
            "Русский",
            "العربية",
            "සිංහල",
            "தமிழ்",
            "日本語",
            "한국어",
            "简体中文",
            "繁體中文",
        )
        assertEquals(expected, rows())
        val titles = isHeading() and hasText(string(R.string.settings_app_language))
        assertEquals(1, compose.onAllNodes(titles).fetchSemanticsNodes().size)
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
            .assertExists()
    }

    @Test
    fun automaticIsSelectedAndATapSetsTheLanguageOnce() {
        val language = FakeAppLanguage()
        show(language)
        assertEquals(1, compose.onAllNodes(radio and isSelected()).fetchSemanticsNodes().size)
        compose.onNode(radio and hasText("Automatic", substring = true)).assertIsSelected()

        val polski = compose.onNode(radio and hasText(LanguageNames.isolated("Polski")))
        polski.performScrollTo().performClick()
        polski.assertIsSelected()
        polski.performClick()
        compose.onNode(radio and hasText("Automatic", substring = true)).assertIsNotSelected()
        assertEquals(listOf<String?>("pl"), language.sets)

        compose.onNode(radio and hasText("Automatic", substring = true)).performClick()
        assertEquals(listOf("pl", null), language.sets)
    }

    @Test
    fun theCurrentChoiceIsChecked() {
        show(FakeAppLanguage(chosen = "zh-Hant"))
        compose.onNode(radio and hasText(LanguageNames.isolated("繁體中文"))).assertIsSelected()
        assertEquals(1, compose.onAllNodes(radio and isSelected()).fetchSemanticsNodes().size)
    }

    @Test
    fun aStaleChoiceShowsAutomaticAndTappingItClearsTheChoice() {
        val language = FakeAppLanguage(chosen = "da")
        show(language)
        val automatic = compose.onNode(radio and hasText("Automatic", substring = true))
        automatic.assertIsSelected()
        automatic.performClick()
        assertEquals(listOf<String?>(null), language.sets)
        automatic.performClick()
        assertEquals(listOf<String?>(null), language.sets)
    }

    @Test
    fun automaticNamesThePhoneLanguage() {
        show(FakeAppLanguage(system = listOf("de-AT", "en")))
        compose.onNode(radio and hasText("Automatic (${LanguageNames.isolated("Deutsch")})"))
            .assertExists()
    }

    /** A phone in European Portuguese: its own variant, not the Brazilian one. */
    @Test
    fun automaticNamesEuropeanPortuguese() {
        show(FakeAppLanguage(system = listOf("pt-PT")))
        val name = LanguageNames.isolated("Português (Portugal)")
        compose.onNode(radio and hasText("Automatic ($name)")).assertIsSelected()
    }

    @Test
    fun everyNameCarriesItsLocale() {
        show()
        for ((tag, res) in LanguageNames.ORDERED) {
            val name = LanguageNames.isolated(string(res))
            val texts = compose.onNode(radio and hasText(name)).fetchSemanticsNode()
                .config.getOrNull(SemanticsProperties.Text).orEmpty()
            val tagged = texts.any { text ->
                text.spanStyles.any { it.item.localeList == LocaleList(tag) }
            }
            assertTrue("$tag is not tagged with its locale", tagged)
        }
    }

    @Test
    fun inEnglishEveryNameStartsAtTheLeft() {
        show()
        for (name in listOf("English", "العربية", "日本語")) {
            val text = text(name)
            assertTrue("$name is not in the left half", text.bounds.left < rootWidth() / 2)
            // The isolate keeps an Arabic name at the start (left) of a left-to-right row.
            assertTrue("$name starts at ${text.lineLeft}", text.lineLeft < 1f)
        }
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w400dp-h2400dp-mdpi")
    fun inArabicEveryNameStartsAtTheRight() {
        show(FakeAppLanguage(chosen = "ar"))
        compose.onNode(radio and hasText(LanguageNames.isolated("العربية"))).assertIsSelected()
        compose.onNodeWithText("لغة التطبيق").assertExists()
        for (name in listOf("English", "العربية", "Deutsch")) {
            val text = text(name)
            assertTrue("$name is not in the right half", text.bounds.right > rootWidth() / 2)
            // The isolate keeps a Latin name at the start (right) of a right-to-left row.
            assertTrue("$name ends at ${text.lineRight}", text.lineRight > text.width - 1f)
        }
    }

    /** Where a name's text node sits and where its first line starts and ends inside it. */
    private class NameText(
        val bounds: Rect,
        val lineLeft: Float,
        val lineRight: Float,
        val width: Float,
    )

    private fun text(name: String): NameText {
        val node = compose.onNodeWithText(LanguageNames.isolated(name), useUnmergedTree = true)
            .fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.first()
        return NameText(
            node.boundsInRoot,
            layout.getLineLeft(0),
            layout.getLineRight(0),
            layout.size.width.toFloat(),
        )
    }

    private fun rootWidth(): Float = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
}
