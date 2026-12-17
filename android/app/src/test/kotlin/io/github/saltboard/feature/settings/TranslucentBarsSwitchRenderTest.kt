// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Settings row of the experimental look ([TranslucentBarsSwitch], #167) on a 360 dp phone at
 * 200 % font (linear, larger than Android 14's non-linear scale) in English, German (long words)
 * and Arabic (right to left): the title "Translucent bars (experimental)" and the hint are laid
 * out whole (no ellipsis, nothing cut at the bottom), inside the row and clear of the switch.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class TranslucentBarsSwitchRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "en-w360dp-h2000dp-mdpi")
    fun englishRowIsWholeAt200PercentFont() =
        assertRowWhole(title = "Translucent bars (experimental)", rtl = false)

    @Test
    @Config(qualifiers = "de-w360dp-h2000dp-mdpi")
    fun germanRowIsWholeAt200PercentFont() =
        assertRowWhole(title = "Durchscheinende Leisten (experimentell)", rtl = false)

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h2000dp-mdpi")
    fun arabicRowIsWholeAt200PercentFont() =
        assertRowWhole(title = "أشرطة شبه شفافة (تجريبي)", rtl = true)

    private fun assertRowWhole(title: String, rtl: Boolean) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, FONT_SCALE)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Box(
                        Modifier.width(SCREEN_DP.dp).padding(horizontal = SaltboardSpacing.gutter),
                    ) {
                        TranslucentBarsSwitch(
                            checked = true,
                            onCheckedChange = {},
                            index = 1,
                            count = 3,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals(title, compose.activity.getString(R.string.settings_translucent_bars))
        val hint = compose.activity.getString(R.string.settings_translucent_bars_hint)
        assertFalse("the hint says what is visible, not 'frosted'", hint.contains("rosted"))

        val row = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState),
        )
            .fetchSemanticsNodes().single().boundsInRoot
        val switchSide = if (rtl) row.left else row.right
        listOf(title, hint).forEach { text ->
            val node = compose.onAllNodes(hasText(text), useUnmergedTree = true)
                .fetchSemanticsNodes().single()
            assertWhole(text, layoutOf(node.config[SemanticsActions.GetTextLayoutResult].action))
            val bounds = node.boundsInRoot
            assertInside(text, bounds, row)
            // The text column ends before the switch (at least a 52 dp switch from the edge).
            val clear = if (rtl) {
                bounds.left >= switchSide + MIN_SWITCH_DP
            } else {
                bounds.right <= switchSide - MIN_SWITCH_DP
            }
            assertTrue("$text runs under the switch: $bounds in $row", clear)
        }
    }

    private fun layoutOf(action: ((MutableList<TextLayoutResult>) -> Boolean)?): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        action?.invoke(results)
        return results.single()
    }

    private fun assertWhole(text: String, layout: TextLayoutResult) {
        assertFalse("$text is cut at the bottom", layout.didOverflowHeight)
        (0 until layout.lineCount).forEach { line ->
            assertFalse("$text ellipsized on line $line", layout.isLineEllipsized(line))
            val ink = layout.getLineRight(line) - layout.getLineLeft(line)
            assertTrue("$text line $line wider than its box", ink <= layout.size.width + 1f)
        }
        assertEquals(
            "$text ends in its last line",
            text.length,
            layout.getLineEnd(layout.lineCount - 1),
        )
    }

    private fun assertInside(text: String, bounds: Rect, row: Rect) {
        val inside = bounds.left >= row.left - 1f && bounds.right <= row.right + 1f &&
            bounds.top >= row.top - 1f && bounds.bottom <= row.bottom + 1f
        assertTrue("$text $bounds outside its row $row", inside)
    }

    private companion object {
        const val SCREEN_DP = 360
        const val FONT_SCALE = 2f

        /** The M3 switch's width; the text must end at least this far from the row's edge. */
        const val MIN_SWITCH_DP = 52f
    }
}
