// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where the bars of a week or month, their line and their values stand ([BarPlot]). */
class PeriodBarsTest {
    private val eps = 0.01f

    private fun plot(values: List<Double?>, line: Double? = null, rtl: Boolean = false) = BarPlot(
        values,
        line,
        PlotSpan(0f, 700f, rtl),
        ground = 110f,
        headroom = 10f,
        stub = 3f,
    )

    @Test
    fun barsStartAtZeroAndTheHighestReachesTheHeadroom() {
        val plot = plot(listOf(10_000.0, 5_000.0, null, 1.0))
        assertEquals(10f, plot.bar(0)!!.top, eps)
        assertEquals(60f, plot.bar(1)!!.top, eps)
        assertNull(plot.bar(2))
        // One step is still seen.
        assertEquals(3f, plot.bar(3)!!.height, eps)
        plot.bar(0)!!.let { assertEquals(110f, it.bottom, eps) }
    }

    @Test
    fun theGoalLineCountsForTheHeight() {
        val plot = plot(listOf(4_000.0), line = 8_000.0)
        assertEquals(10f, plot.lineY!!, eps)
        assertEquals(60f, plot.bar(0)!!.top, eps)
        assertNull(plot(listOf(4_000.0)).lineY)
        // Nothing to draw is no reason to fail.
        assertNull(plot(listOf(null, null)).bar(0))
    }

    @Test
    fun theOldestDayStandsAtTheStart() {
        val values = List<Double?>(7) { 1.0 }
        assertEquals(50f, plot(values).middle(0), eps)
        assertEquals(650f, plot(values, rtl = true).middle(0), eps)
    }

    @Test
    fun aValueStandsOnItsBarElseAboveItElseNowhere() {
        val bar = Size(40f, 80f)
        assertEquals(BarText.Inside, BarText.placeOf(38f, 16f, bar, slot = 50f))
        assertEquals(BarText.Above, BarText.placeOf(46f, 16f, bar, slot = 50f))
        assertEquals(BarText.Above, BarText.placeOf(38f, 16f, Size(40f, 9f), slot = 50f))
        assertEquals(BarText.None, BarText.placeOf(72f, 32f, bar, slot = 50f))
        // A value above the highest bar still stands inside the chart.
        val low = plot(listOf(10_000.0, 100.0))
        assertEquals(true, low.textSpot(1, width = 60, height = 8, pad = 3f)!!.bottom <= 110f)
    }

    /** The goal line leaves out the value of a day just under it, which stands above its bar. */
    @Test
    fun theLineNeverStrikesThroughAValue() {
        // Bars of 76 px in slots of 100 px: the first passes the line, the second ends just under it.
        val plot = plot(listOf(9_000.0, 7_500.0, null, null, null, null, null), line = 8_000.0)
        val y = plot.lineY!!
        assertEquals(true, plot.bar(0)!!.top < y && plot.bar(1)!!.top > y)
        val value = Rect(102f, y - 4f, 198f, y + 4f)
        val pieces = plot.linePieces(listOf(null, value))
        assertEquals(listOf(null, 0, null, null), pieces.map { it.bar })
        assertEquals(value.left, pieces[2].to, eps)
        assertEquals(value.right, pieces[3].from, eps)
        assertEquals(700f, pieces.last().to, eps)
        // Without a value in its way the line is whole.
        assertEquals(3, plot.linePieces(emptyList()).size)
    }
}
