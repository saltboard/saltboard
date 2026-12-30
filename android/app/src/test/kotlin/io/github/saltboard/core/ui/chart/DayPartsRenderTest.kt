// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** [DayCurve] and [SaltboardStackedBar] as they are drawn, in both directions. Synthetic values. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w411dp-h800dp-mdpi",
    application = android.app.Application::class,
)
class DayPartsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val colors = DayCurveColors(line = Color.Blue, fill = Color.Green, ink = Color.Red)
    private val points =
        listOf(DayPoint(0.0, 20.0), DayPoint(6.0, 80.0), DayPoint(18.0, 40.0))

    private var drawn by mutableStateOf<Pair<LayoutDirection, @Composable () -> Unit>?>(null)

    /** Draws [content] in place of what this test drew before. */
    private fun draw(rtl: Boolean, content: @Composable () -> Unit): Bitmap {
        val first = drawn == null
        drawn = (if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) to content
        if (first) {
            compose.setContent {
                val (direction, shown) = checkNotNull(drawn)
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    SaltboardTheme(darkTheme = false, dynamicColor = false) {
                        Box(Modifier.testTag(TAG).requiredWidth(240.dp).background(Color.White)) {
                            shown()
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        return compose.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
    }

    private fun Bitmap.columnsOf(color: Color): List<Int> =
        (0 until width).filter { x -> (0 until height).any { getPixel(x, it) == color.toArgb() } }

    /** At 18 of 24 hours: three quarters along the day, from the side reading starts on. */
    private fun assertDotAt(x: Int, rtl: Boolean) {
        val dot = draw(rtl) { DayCurve(points, emptyList(), colors, Modifier.height(60.dp)) }
            .columnsOf(colors.ink)
        assertEquals(x.toDouble(), dot.average(), 2.0)
    }

    @Test
    fun theDotIsAtTheLastPoint() = assertDotAt(180, rtl = false)

    @Test
    fun theDayRunsTheOtherWayInArabic() = assertDotAt(60, rtl = true)

    /** A value of midnight stands at the card's text margin, whole and over the rising line. */
    @Test
    fun theLabelOfTheFirstPointIsClearOfTheEdgeAndTheLine() {
        listOf(false, true).forEach { rtl ->
            val lowest = listOf(DayMark(points.first(), "20"))
            val plain = draw(rtl) { DayCurve(points, emptyList(), colors, Modifier.height(60.dp)) }
            val image = draw(rtl) { DayCurve(points, lowest, colors, Modifier.height(60.dp)) }
            val label = image.columnsOf(colors.ink) - plain.columnsOf(colors.ink).toSet()
            assertTrue("$label", label.size > 2)
            val inset = if (rtl) image.width - 1 - label.max() else label.min()
            assertTrue("$inset from the edge", inset in 12..17)
            label.forEach { x ->
                val rows = 0 until image.height
                val ink = rows.last { image.getPixel(x, it) == colors.ink.toArgb() }
                val line = rows.first { plain.getPixel(x, it) == colors.line.toArgb() }
                assertTrue("column $x: text down to $ink, line from $line", ink < line)
            }
        }
    }

    @Test
    fun withoutRoomOrPointsNothingIsDrawn() {
        val image = draw(rtl = false) {
            Column {
                DayCurve(points.take(1), emptyList(), colors, Modifier.height(30.dp))
                DayCurve(points, emptyList(), colors, Modifier.height(0.dp))
                Box(Modifier.requiredWidth(0.dp)) {
                    DayCurve(points, emptyList(), colors, Modifier.height(30.dp))
                }
            }
        }
        assertEquals(emptyList<Int>(), image.columnsOf(colors.ink) + image.columnsOf(colors.line))
    }

    /** Heights and stripes tell the parts apart where their colours do not. */
    @Test
    fun aPartHasItsHeightAndItsStripes() {
        val image = draw(rtl = false) {
            SaltboardStackedBar(
                listOf(
                    SaltboardStackSegment(1.0, Color.Blue),
                    SaltboardStackSegment(1.0, Color.Red, level = 0.5f),
                    SaltboardStackSegment(1.0, Color.Green, fill = SegmentFill.Striped),
                ),
                height = 40.dp,
            )
        }
        fun filled(x: Int, color: Color) =
            (0 until image.height).count { image.getPixel(x, it) == color.toArgb() }
        assertEquals(40, filled(40, Color.Blue))
        assertEquals(20, filled(120, Color.Red))
        val striped = filled(200, Color.Green)
        assertTrue("$striped of 40 rows", striped in 5..30)
    }

    private companion object {
        const val TAG = "drawn"
    }
}
