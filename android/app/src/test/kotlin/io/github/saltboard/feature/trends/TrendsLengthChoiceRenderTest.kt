// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.testing.HAS_LAYOUT
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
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
 * Week | Month in every shipped language on phones from 320 dp and at up to 200 % font: two buttons
 * of one width, at least 48 dp high, side by side over the width of the cards, each with its whole
 * label.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class TrendsLengthChoiceRenderTest(private val language: String) {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule(language)).around(compose)

    @Test
    fun bothLengthsShareTheRowWithTheirWholeLabels() {
        compose.showInWindows(WindowSize.PHONES) {
            TrendsLengthChoice(TrendsPeriod.Week, onSelect = {})
        }
        val density = compose.density.density
        WindowSize.PHONES.forEach { size ->
            val where = "$language $size"
            val buttons = compose.onAllNodes(IS_CHOICE and size.holds()).fetchSemanticsNodes()
            assertEquals(where, 2, buttons.size)
            val (week, month) = buttons
            assertEquals("$where: one row", week.positionInRoot.y, month.positionInRoot.y)
            assertEquals("$where: one width", week.size.width.toFloat(), month.size.width * 1f, 1f)
            val labels = compose
                .onAllNodes(
                    HAS_LAYOUT and size.holds() and hasAnyAncestor(IS_CHOICE),
                    useUnmergedTree = true,
                )
                .fetchSemanticsNodes()
            buttons.zip(labels).forEach { (button, label) ->
                val height = button.size.height / density
                assertTrue("$where: $height dp high", height >= TARGET_DP)
                assertTrue("$where: outside its button", label.isInside(button))
                assertEquals(where, emptyList<String>(), label.textProblems(language))
            }
        }
    }

    companion object {
        private const val TARGET_DP = 48f
        private val IS_CHOICE =
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
