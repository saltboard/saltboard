// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A column chart in two parts as drawn (android/docs/design.md section 5): the order and the full
 * colours of the parts, a tiny and a missing one, right to left, and 90 thin bars. Its bars end
 * where those of the same chart without parts do.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w400dp-h1200dp-xhdpi",
    application = android.app.Application::class,
)
class ColumnPartsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Both parts, a tiny first one, the first alone, the second alone, and nothing known. */
    private val week = listOf(2_000.0, 2_400.0, 1_500.0, 1_800.0, 2_100.0)
    private val parts = listOf(800.0, 1.0, 1_500.0, 0.0, null)

    private fun show(
        values: List<Double>,
        first: List<Double?>,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) = compose.setContent {
        SaltboardTheme(darkTheme = false, dynamicColor = false) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Column(Modifier.width(360.dp).background(Color.White)) {
                    SaltboardColumnChart(
                        values = values,
                        modifier = Modifier.testTag(PARTS),
                        color = FIRST,
                        highlightIndex = 0,
                        parts = ColumnParts(first, SECOND, UNKNOWN),
                    )
                    SaltboardColumnChart(
                        values = values,
                        modifier = Modifier.testTag(WHOLE),
                        color = FIRST,
                    )
                }
            }
        }
    }

    private fun pixels(tag: String) = compose.onNodeWithTag(tag).captureToImage().toPixelMap()

    /** The rows of [color] in the middle of bar [i] of [count], from the top; null for none. */
    private fun PixelMap.rows(color: Color, i: Int, count: Int, plot: IntRange): IntRange? {
        val x = plot.first + ((i + 0.5f) * (plot.last - plot.first) / count).toInt()
        val found = (0 until height).filter { y -> this[x, y] == color }
        return if (found.isEmpty()) null else found.min()..found.max()
    }

    /** From the first to the last bar with their slots, measured on the chart without parts. */
    private fun plot(count: Int): IntRange {
        val map = pixels(WHOLE)
        val inked = (0 until map.width).filter { x ->
            (0 until map.height).any { y -> map[x, y] == FIRST }
        }
        // A bar is 60 % of its slot: 20 % of a slot stands on both sides.
        val bars = (inked.max() - inked.min() + 1).toFloat()
        val side = bars / (count - 0.4f) * 0.2f
        return (inked.min() - side).toInt()..(inked.max() + side).toInt()
    }

    @Test
    fun theFirstPartStandsBelowAndTheTopIsTheValue() {
        show(week, parts)
        val plot = plot(week.size)
        val map = pixels(PARTS)
        val whole = pixels(WHOLE)
        fun rows(color: Color, i: Int) = map.rows(color, i, week.size, plot)
        week.indices.forEach { i ->
            val bar = whole.rows(FIRST, i, week.size, plot)!!
            val drawn = listOfNotNull(rows(FIRST, i), rows(SECOND, i), rows(UNKNOWN, i))
            assertEquals("top of bar $i", bar.first, drawn.minOf { it.first })
            assertEquals("bottom of bar $i", bar.last, drawn.maxOf { it.last })
        }
        val first = rows(FIRST, 0)!!
        val second = rows(SECOND, 0)!!
        assertTrue("$second above $first", second.last < first.first - 1)
        val share = (first.last - first.first + 1f) / (first.last - second.first + 1f)
        assertEquals(0.4f, share, 0.03f)
        // 2 dp of a part that would be a fraction of a pixel.
        val tiny = rows(FIRST, 1)!!
        assertEquals(4, tiny.last - tiny.first + 1)
        assertNull("the first part alone", rows(SECOND, 2))
        assertNull("the second part alone", rows(FIRST, 3))
        assertNull("nothing known", rows(FIRST, 4) ?: rows(SECOND, 4))
    }

    @Test
    fun rightToLeftTheFirstBarIsAtTheRight() {
        show(week, parts, LayoutDirection.Rtl)
        val plot = plot(week.size)
        val map = pixels(PARTS)
        assertTrue(map.rows(UNKNOWN, 0, week.size, plot) != null)
        assertTrue(map.rows(SECOND, 4, week.size, plot) != null)
        assertNull(map.rows(UNKNOWN, 4, week.size, plot))
    }

    /** No gap: a light line across bars of 2 dp would make them a pattern. */
    @Test
    fun ninetyThinBarsHaveBothPartsAndNoGap() {
        show(List(90) { 2_000.0 }, List(90) { 800.0 })
        val map = pixels(PARTS)
        val x = (0 until map.width).first { x ->
            (0 until map.height).count { y -> map[x, y] == SECOND } > 20
        }
        val second = (0 until map.height).filter { map[x, it] == SECOND }
        val first = (0 until map.height).filter { map[x, it] == FIRST }
        // At most the row that both share.
        assertTrue("${second.max()} ${first.min()}", first.min() - second.max() <= 2)
    }

    private companion object {
        const val PARTS = "parts"
        const val WHOLE = "whole"
        val FIRST = Color(0xFFAA0000)
        val SECOND = Color(0xFF0000AA)
        val UNKNOWN = Color(0xFF008800)
    }
}
