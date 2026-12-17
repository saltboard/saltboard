// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
 * The Settings rows of the experimental appearance options ([ExperimentalSwitch]: "Translucent
 * bars", #167; "Smooth corners", #42) on a 360 dp phone at 200 % font (linear, larger than
 * Android 14's non-linear scale) in English, German (long words) and Arabic (right to left): each
 * title and hint is laid out whole (no ellipsis, nothing cut at the bottom), inside its row and
 * clear of the switch.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ExperimentalSwitchRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "en-w360dp-h2000dp-mdpi")
    fun englishRowsAreWholeAt200PercentFont() = assertRowsWhole(
        translucentBars = "Translucent bars (experimental)",
        smoothCorners = "Smooth corners (experimental)",
        rtl = false,
    )

    @Test
    @Config(qualifiers = "de-w360dp-h2000dp-mdpi")
    fun germanRowsAreWholeAt200PercentFont() = assertRowsWhole(
        translucentBars = "Durchscheinende Leisten (experimentell)",
        smoothCorners = "Weiche Ecken (experimentell)",
        rtl = false,
    )

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h2000dp-mdpi")
    fun arabicRowsAreWholeAt200PercentFont() = assertRowsWhole(
        translucentBars = "أشرطة شبه شفافة (تجريبي)",
        smoothCorners = "زوايا ناعمة (تجريبي)",
        rtl = true,
    )

    private fun assertRowsWhole(translucentBars: String, smoothCorners: String, rtl: Boolean) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, FONT_SCALE)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Box(
                        Modifier.width(SCREEN_DP.dp).padding(horizontal = SaltboardSpacing.gutter),
                    ) {
                        Column {
                            ExperimentalSwitch(
                                title = R.string.settings_translucent_bars,
                                hint = R.string.settings_translucent_bars_hint,
                                checked = true,
                                onCheckedChange = {},
                                index = 0,
                                count = 2,
                            )
                            ExperimentalSwitch(
                                title = R.string.settings_smooth_corners,
                                hint = R.string.settings_smooth_corners_hint,
                                checked = false,
                                onCheckedChange = {},
                                index = 1,
                                count = 2,
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val rows = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState),
        )
            .fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.top }
        assertEquals(2, rows.size)
        assertRowWhole(
            translucentBars,
            R.string.settings_translucent_bars,
            R.string.settings_translucent_bars_hint,
            rows[0],
            rtl,
        )
        assertRowWhole(
            smoothCorners,
            R.string.settings_smooth_corners,
            R.string.settings_smooth_corners_hint,
            rows[1],
            rtl,
        )
    }

    /**
     * The row at [row] shows [title] (the string [titleRes]) and its hint [hintRes], each laid out
     * whole, inside the row and clear of its switch.
     */
    private fun assertRowWhole(
        title: String,
        @StringRes titleRes: Int,
        @StringRes hintRes: Int,
        row: Rect,
        rtl: Boolean,
    ) {
        assertEquals(title, compose.activity.getString(titleRes))
        val hint = compose.activity.getString(hintRes)
        assertFalse("the hint says what is visible, not 'frosted'", hint.contains("rosted"))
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
