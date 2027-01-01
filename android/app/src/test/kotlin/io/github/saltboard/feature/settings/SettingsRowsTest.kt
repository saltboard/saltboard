// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.SegmentedGroup
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.talkBackText
import io.github.saltboard.testing.wholeBounds
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The rows of Settings: a link says once that it leaves the app, a row that opens a page of the app
 * does not, and the buttons of a choice keep their distance from the text above them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h3000dp-mdpi",
    application = android.app.Application::class,
)
class SettingsRowsTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aLinkSaysOnceThatItLeavesTheApp() {
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                Column {
                    AccountGroup(showPicture = false, onShowPicture = {}, onReplaceKey = {})
                    LanguageGroup(AnnotatedString("English"), true, {}, {})
                    TodayAndWeightGroup(showWeight = true, onShowWeight = {}, onArrangeToday = {})
                    LegalGroup(onOpenConnect = {}, onOpenLicenses = {})
                    AboutGroup(onVersionTap = {})
                }
            }
        }
        val says = mapOf(
            R.string.login_create_key to OUTSIDE,
            R.string.settings_open_connect to OUTSIDE,
            R.string.settings_contributors to OUTSIDE,
            R.string.settings_email to OUTSIDE,
            R.string.settings_releases to OUTSIDE,
            R.string.settings_contact to GITHUB,
            R.string.settings_report_mistake to GITHUB,
            R.string.settings_privacy_policy to GITHUB,
            R.string.settings_licenses to null,
            R.string.arrange_title to null,
            R.string.settings_app_language to null,
            R.string.settings_replace_key to null,
        )
        for ((title, where) in says) {
            val read = spoken(compose.activity.getString(title))
            val found = listOf(OUTSIDE, GITHUB).filter { it in read }
            assertEquals(read, listOfNotNull(where), found)
            if (where != null) assertEquals(read, 2, read.split(where).size)
        }
    }

    /** The row that starts with [title], as TalkBack reads it. */
    private fun spoken(title: String): String {
        val row = compose.onNode(hasText(title) and CLICKS).fetchSemanticsNode().id
        return compose.onNode(
            SemanticsMatcher("the row $title") { it.id == row },
            useUnmergedTree = true,
        ).fetchSemanticsNode().talkBackText()
    }

    @Test
    fun theButtonsKeepTheirDistanceFromTheTextAboveThem() {
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                SegmentedGroup {
                    row { ThemeRow(AppTheme.System, {}, it) }
                    row { ColorStyleRow(ColorStyle.Calm, {}, it) }
                    row { ClockFormatRow(ClockFormat.System, {}, it) }
                }
            }
        }
        val title = gap(R.string.settings_theme, "Theme")
        val colors = gap(R.string.settings_color_style_hint, "Colors")
        val clock = gap(R.string.settings_clock_format_hint, "Time format")
        assertEquals(colors, clock, 1f)
        assertEquals("under a title as under a hint", colors, title, 1f)
    }

    /** From the lower edge of the text [above] to the buttons of the setting [name]. */
    private fun gap(above: Int, name: String): Float {
        val text = compose.onNode(
            hasText(compose.activity.getString(above)),
            useUnmergedTree = true,
        ).fetchSemanticsNode().wholeBounds
        val button = compose.onAllNodes(
            SemanticsMatcher("a button of $name") { node ->
                node.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton &&
                    node.talkBackText().startsWith("$name, ")
            },
            useUnmergedTree = true,
        ).fetchSemanticsNodes().first().wholeBounds
        return button.top - text.bottom
    }

    private companion object {
        const val OUTSIDE = "Opens outside the app"
        const val GITHUB = "Opens GitHub"
        val CLICKS = hasClickAction()
    }
}
