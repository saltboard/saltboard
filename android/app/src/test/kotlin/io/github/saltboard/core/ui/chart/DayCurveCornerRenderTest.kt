// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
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

/**
 * The end of a [DayCurve] on a day that is over or nearly so, at the bottom of a card: its dot and
 * line lie inside the card's outline, which is drawn on its own to compare with. In both
 * directions, at the heights the curve has at 100 and 200 % font, and with the smallest and the
 * largest corners a card can have. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w411dp-h800dp-mdpi",
    application = android.app.Application::class,
)
class DayCurveCornerRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private data class Look(val rtl: Boolean, val fontScale: Float, val corner: Dp)

    private val looks = listOf(false, true).flatMap { rtl ->
        listOf(1f, 2f).flatMap { font -> listOf(20.dp, 32.dp).map { Look(rtl, font, it) } }
    }

    private val colors = DayCurveColors(line = Color.Blue, fill = Color.Green, ink = Color.Red)

    private var drawn by mutableStateOf<Pair<Look, @Composable () -> Unit>?>(null)

    /** Draws [content] at the bottom of the place of a card, which itself is not drawn. */
    private fun draw(look: Look, content: @Composable () -> Unit): Bitmap {
        val first = drawn == null
        drawn = look to content
        if (first) {
            compose.setContent {
                val (now, shown) = checkNotNull(drawn)
                val direction = if (now.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    val card = SaltboardTheme.corners.shape(now.corner)
                    CompositionLocalProvider(
                        LocalLayoutDirection provides direction,
                        LocalDensity provides Density(LocalDensity.current.density, now.fontScale),
                    ) {
                        MaterialTheme(shapes = MaterialTheme.shapes.copy(large = card)) {
                            Box(
                                Modifier.testTag(TAG).requiredSize(WIDTH.dp, 160.dp)
                                    .background(Color.White),
                                contentAlignment = Alignment.BottomStart,
                            ) { shown() }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        return compose.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
    }

    private fun curve(look: Look, vararg points: DayPoint): Bitmap {
        val height = if (look.fontScale > 1f) 72.dp else 42.dp
        return draw(look) {
            DayCurve(
                points.toList(),
                listOf(DayMark(points[1], "80")),
                colors,
                Modifier.height(height),
            )
        }
    }

    private fun Bitmap.placesOf(color: Color): Set<Pair<Int, Int>> =
        (0 until width).flatMap { x -> (0 until height).map { x to it } }
            .filterTo(mutableSetOf()) { (x, y) -> getPixel(x, y) == color.toArgb() }

    /** The day from its middle on: there the line leads to the dot. */
    private fun Set<Pair<Int, Int>>.atTheEnd(look: Look) =
        filter { (x, _) -> if (look.rtl) x < WIDTH / 2 else x > WIDTH / 2 }

    /** A day whose last points are [end]. */
    private fun assertEndsInsideTheCard(vararg end: DayPoint) = looks.forEach { look ->
        val card = draw(look) {
            Box(Modifier.fillMaxSize().background(Color.Black, MaterialTheme.shapes.large))
        }.placesOf(Color.Black)
        val day = curve(look, DayPoint(0.0, 50.0), DayPoint(6.0, 80.0), *end)
        val dot = day.placesOf(colors.ink).atTheEnd(look)
        val line = day.placesOf(colors.line).atTheEnd(look)
        assertTrue("$look: the dot", dot.size > 30 && line.isNotEmpty())
        assertEquals("$look: cut off", emptyList<Any>(), (dot + line).filter { it !in card })
        // Its fill goes on to the side of the card.
        val side = if (look.rtl) 0 else WIDTH - 1
        val fill = day.placesOf(colors.fill)
        assertTrue("$look: the fill", fill.any { (x, _) -> x == side })
    }

    @Test
    fun aLowEndIsInsideTheRoundCorner() =
        assertEndsInsideTheCard(DayPoint(21.0, 30.0), DayPoint(24.0, 20.0))

    @Test
    fun aHighEndIsInsideTheRoundCorner() =
        assertEndsInsideTheCard(DayPoint(21.0, 30.0), DayPoint(24.0, 80.0))

    /** Late in the evening the last point is in the corner, too, though the day is still open. */
    @Test
    fun aLateEveningIsInsideTheRoundCorner() =
        assertEndsInsideTheCard(DayPoint(21.0, 30.0), DayPoint(22.5, 20.0))

    /** A low point before a high end needs more room than the end itself. */
    @Test
    fun aLowPointBeforeAHighEndIsInsideTheRoundCorner() =
        assertEndsInsideTheCard(DayPoint(22.5, 20.0), DayPoint(24.0, 60.0))

    /**
     * A day that is still open keeps its scale: 15 of 24 hours are at five eighths of the width.
     */
    @Test
    fun anOpenDayHasTheWholeWidth() = looks.forEach { look ->
        val day = curve(look, DayPoint(0.0, 50.0), DayPoint(6.0, 80.0), DayPoint(15.0, 20.0))
        val dot = day.placesOf(colors.ink).atTheEnd(look).map { (x, _) -> x }
        val at = WIDTH * 5 / 8.0
        assertEquals("$look", if (look.rtl) WIDTH - at else at, dot.average(), 1.0)
    }

    private companion object {
        const val TAG = "card"

        /** Half of a phone 360 dp wide. */
        const val WIDTH = 158
    }
}
