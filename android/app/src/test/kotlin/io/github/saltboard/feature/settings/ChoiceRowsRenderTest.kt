// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import io.github.saltboard.core.ui.components.SegmentedGroup
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.feature.login.ClockFormatRow as LoginClockFormatRow
import io.github.saltboard.feature.login.UnitsRow as LoginUnitsRow
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.assertNoProblems
import io.github.saltboard.testing.holds
import io.github.saltboard.testing.isInside
import io.github.saltboard.testing.shippedLanguages
import io.github.saltboard.testing.showInWindows
import io.github.saltboard.testing.textProblems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The choices on connected buttons, in Settings (units, time format, theme, colours) and on Login
 * (units, time format), in every shipped language on phones from 320 dp and at up to 200 % font:
 * every title, hint and button label is whole, and every label lies inside its button.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ChoiceRowsRenderTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    @Test
    fun noLabelIsCut() {
        compose.showInWindows(WindowSize.PHONES) {
            Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s)) {
                SegmentedGroup {
                    row { UnitsRow(UnitSystem.Metric, {}, it) }
                    row { ClockFormatRow(ClockFormat.System, {}, it) }
                    row { ThemeRow(AppTheme.System, {}, it) }
                    row { ColorStyleRow(ColorStyle.Calm, {}, it) }
                }
                LoginUnitsRow {}
                LoginClockFormatRow {}
            }
        }
        assertNoProblems(WindowSize.PHONES.flatMap { size -> problems(size) })
    }

    private fun problems(size: WindowSize): List<String> {
        val texts = compose.onAllNodes(HAS_LAYOUT and size.holds(), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .flatMap { it.textProblems(language) }
        val buttons = compose.onAllNodes(BUTTON and size.holds()).fetchSemanticsNodes()
        val labels = compose.onAllNodes(
            HAS_LAYOUT and size.holds() and hasAnyAncestor(BUTTON),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertEquals("$language $size", CHOICES, buttons.size)
        assertEquals("$language $size", CHOICES, labels.size)
        val outside = buttons.zip(labels).filterNot { (button, label) -> label.isInside(button) }
        return (texts + outside.map { "button ${it.first.id}: its label is outside" })
            .map { "$size: $it" }
    }

    @Test
    fun aTapChoosesTheColours() {
        var chosen by mutableStateOf(ColorStyle.Calm)
        val size = WindowSize(widthDp = 411, fontScale = 1f)
        compose.showInWindows(listOf(size)) {
            SegmentedGroup { row { ColorStyleRow(chosen, { style -> chosen = style }, it) } }
        }
        val buttons = compose.onAllNodes(BUTTON)
        val nodes: List<SemanticsNode> = buttons.fetchSemanticsNodes()
        assertEquals(ColorStyle.entries.size, nodes.size)
        assertTrue("side by side", nodes.map { it.positionInRoot.y }.distinct().size == 1)
        buttons[0].assertIsSelected()
        buttons[1].performClick()
        compose.waitForIdle()
        assertEquals(ColorStyle.Vivid, chosen)
        buttons[1].assertIsSelected()
    }

    companion object {
        private val BUTTON =
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

        /** Two units and three formats, twice, three themes and two colour styles. */
        private const val CHOICES = 15

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
