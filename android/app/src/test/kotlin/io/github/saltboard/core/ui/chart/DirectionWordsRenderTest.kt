// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The words "faster" and "slower" of the lap chart keep clear of the label of a bar, in both
 * directions and at 100 and 200 % font: they stand at the start, move to the end where the label is
 * near, and are left out where the end has no room either. The words are drawn blue and the labels
 * green here, so the pixels tell them apart.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w400dp-h2400dp-xhdpi",
    application = android.app.Application::class,
)
class DirectionWordsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Where the chart lies: its direction and font. */
    private data class Case(val direction: LayoutDirection, val font: Float)

    private val cases = LayoutDirection.entries.flatMap { direction ->
        listOf(1f, 2f).map { Case(direction, it) }
    }

    /**
     * The columns of the word and of the label on one side of the zero line, from the start edge.
     */
    private class Side(val word: IntRange?, val label: IntRange?, val width: Int)

    /** Eight laps, the one at [index] with a label and [value]; the others near the average. */
    private fun laps(index: Int, value: Double) = List(8) {
        val near = if (value > 0) -0.5 else 0.5
        DivergingBar(
            weight = 1.0,
            value = if (it == index) value else near,
            style = DivergingBarStyle.Strong,
            directLabel = "7:41".takeIf { _ -> it == index },
        )
    }

    private fun show(bars: List<DivergingBar>, widthDp: Int = 360) = compose.setContent {
        SaltboardTheme(darkTheme = false, dynamicColor = false) {
            val colors = MaterialTheme.colorScheme.copy(
                onSurfaceVariant = Color.Blue,
                onSurface = Color.Green,
                outlineVariant = Color.White,
            )
            MaterialTheme(colorScheme = colors) {
                Column {
                    cases.forEach { case ->
                        val density = Density(LocalDensity.current.density, case.font)
                        CompositionLocalProvider(
                            LocalLayoutDirection provides case.direction,
                            LocalDensity provides density,
                        ) {
                            SaltboardDivergingBarChart(
                                bars = bars,
                                span = 5.0,
                                color = Color.Red,
                                upLabel = "faster",
                                downLabel = "slower",
                                topAxis = "",
                                zeroAxis = "",
                                bottomAxis = "",
                                description = "",
                                modifier = Modifier
                                    .width(widthDp.dp)
                                    .background(Color.White)
                                    .testTag(case.toString()),
                            )
                        }
                    }
                }
            }
        }
    }

    /** What stands at the top ([up]) or at the bottom of the chart of [case]. */
    private fun side(case: Case, up: Boolean): Side {
        val pixels = compose.onNodeWithTag(case.toString()).captureToImage().toPixelMap()
        val band = pixels.height * 2 / 5
        val rows = if (up) 0 until band else pixels.height - band until pixels.height
        val rtl = case.direction == LayoutDirection.Rtl
        return Side(
            word = pixels.columns(rows, rtl) { it.blue - maxOf(it.red, it.green) },
            label = pixels.columns(rows, rtl) { it.green - maxOf(it.red, it.blue) },
            width = pixels.width,
        )
    }

    private fun PixelMap.columns(rows: IntRange, rtl: Boolean, ink: (Color) -> Float): IntRange? {
        val found = (0 until width).filter { x -> rows.any { y -> ink(this[x, y]) > INK } }
            .map { if (rtl) width - 1 - it else it }
        return if (found.isEmpty()) null else found.min()..found.max()
    }

    /** The first lap has the label: the word of its side stands at the end, 8 dp or more away. */
    private fun assertMoves(up: Boolean) {
        show(laps(index = 0, value = if (up) 5.0 else -5.0))
        val gap = with(compose.density) { 8.dp.toPx() }
        cases.forEach { case ->
            val near = side(case, up)
            val label = checkNotNull(near.label) { "$case label" }
            val word = checkNotNull(near.word) { "$case word" }
            assertTrue("$case: label $label, word $word", word.first - label.last >= gap)
            assertTrue("$case: word $word of ${near.width}", word.last > near.width * 0.8)
            assertAtTheStart(case, side(case, !up))
        }
    }

    private fun assertAtTheStart(case: Case, side: Side) {
        val word = checkNotNull(side.word) { "$case word" }
        assertTrue("$case: word $word", word.first <= with(compose.density) { 3.dp.toPx() })
    }

    @Test
    fun fasterMovesAwayFromAFastFirstLap() = assertMoves(up = true)

    @Test
    fun slowerMovesAwayFromASlowFirstLap() = assertMoves(up = false)

    @Test
    fun theWordsStayAtTheStartWhenTheLabelIsFarAway() {
        show(laps(index = 6, value = 5.0))
        cases.forEach { case ->
            val sides = listOf(true, false).map { side(case, it) }
            assertEquals("$case", listOf(true, false), sides.map { it.label != null })
            sides.forEach { assertAtTheStart(case, it) }
        }
    }

    @Test
    fun aWordWithoutRoomIsLeftOut() {
        show(laps(index = 0, value = 5.0), widthDp = 104)
        cases.forEach { case ->
            assertNotNull("$case label", side(case, up = true).label)
            assertNull("$case word", side(case, up = true).word)
            assertAtTheStart(case, side(case, up = false))
        }
    }

    private companion object {
        /** How much a pixel leans to a colour before it counts as ink of it. */
        const val INK = 0.3f
    }
}
