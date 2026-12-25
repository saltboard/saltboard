// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.ui.geometry.Size
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the bars of a week or month, their line and their values stand ([BarPlot]). */
class PeriodBarsTest {
    private val eps = 0.01f

    /** Slots of 100 px and bars from zero to 110; a text is 16 px high. */
    private fun plot(
        values: List<Double?>,
        line: Double? = null,
        rtl: Boolean = false,
        textWidth: Float? = null,
        lines: List<Double?> = values.map { line },
    ) = BarPlot(
        values,
        lines,
        PlotSpan(0f, 100f * values.size, rtl),
        ground = 110f,
        stub = 3f,
        texts = ValueRoom(
            sizes = values.map { value ->
                textWidth?.takeIf { value != null }?.let { Size(it, 16f) }
            },
            pad = 3f,
            side = 1f,
            gap = 2f,
        ),
    )

    @Test
    fun barsStartAtZeroAndTheHighestReachesTheTop() {
        val plot = plot(listOf(11_000.0, 5_500.0, null, 1.0))
        assertEquals(0f, plot.bar(0)!!.top, eps)
        assertEquals(55f, plot.bar(1)!!.top, eps)
        assertNull(plot.bar(2))
        // One step is still seen.
        assertEquals(3f, plot.bar(3)!!.height, eps)
        assertEquals(110f, plot.bar(0)!!.bottom, eps)
    }

    @Test
    fun theGoalLineCountsForTheHeight() {
        val plot = plot(listOf(4_000.0), line = 8_000.0)
        assertEquals(0f, plot.lineY(0)!!, eps)
        assertEquals(55f, plot.bar(0)!!.top, eps)
        assertNull(plot(listOf(4_000.0)).lineY(0))
        assertTrue(plot(listOf(4_000.0)).linePieces(GAP).isEmpty())
        // Nothing to draw is no reason to fail.
        assertNull(plot(listOf(null, null)).bar(0))
    }

    @Test
    fun theOldestDayStandsAtTheStart() {
        val values = List<Double?>(7) { 1.0 }
        assertEquals(50f, plot(values).middle(0), eps)
        assertEquals(650f, plot(values, rtl = true).middle(0), eps)
    }

    /** Every bar has its number, or none has: the highest day never stands without one alone. */
    @Test
    fun theNumbersStandOnAllBarsOrOnNone() {
        val week = listOf(10_724.0, 6_523.0, 300.0, null)
        val narrow = plot(week, textWidth = 70f)
        assertTrue(narrow.showsValues)
        assertEquals(76f, narrow.bar(0)!!.width, eps)
        // The bars grow for them, down to a gap of 2 px.
        val wide = plot(week, textWidth = 96f)
        assertEquals(98f, wide.bar(0)!!.width, eps)
        for (plot in listOf(narrow, wide)) (0..2).forEach { assertNotNull(plot.textSpot(it)) }
        assertNull(wide.textSpot(3))
        val tooWide = plot(week, textWidth = 97f)
        assertFalse(tooWide.showsValues)
        week.indices.forEach { assertNull(tooWide.textSpot(it)) }
        assertEquals(76f, tooWide.bar(0)!!.width, eps)
    }

    @Test
    fun aNumberStandsInItsBarOrOnTopOfALowOne() {
        val plot = plot(listOf(11_000.0, 300.0), textWidth = 70f)
        assertEquals(3f, plot.textSpot(0)!!.top, eps)
        val low = plot.textSpot(1)!!
        assertEquals(plot.bar(1)!!.top - 3f, low.bottom, eps)
        assertTrue(low.top >= 0f)
    }

    /** The number of a day that has just reached the goal moves under the line. */
    @Test
    fun theLineNeverStrikesThroughANumber() {
        val values = listOf(11_000.0, 8_300.0, 7_900.0, 8_000.0)
        val plot = plot(values, line = 8_000.0, textWidth = 70f)
        val y = plot.lineY(0)!!
        for (i in values.indices) {
            val spot = plot.textSpot(i)!!
            assertFalse("day $i", y in spot.top..spot.bottom)
            assertTrue(spot.bottom <= 110f)
        }
        assertEquals(y + 3f, plot.textSpot(1)!!.top, eps)
        // A goal far under the highest day passes the number on top of a low bar: the line stops.
        val low = plot(listOf(11_000.0, 300.0), line = 1_500.0, textWidth = 70f)
        val spot = low.textSpot(1)!!
        assertTrue(low.lineY(1)!! in spot.top..spot.bottom)
        assertTrue(low.linePieces(GAP).none { it.from < spot.right && it.to > spot.left })
        assertEquals(200f, low.linePieces(GAP).last().to, eps)
    }

    /** Low bars under the line: nothing crosses it, so only the goals decide where it breaks. */
    @Test
    fun equalGoalsAreOneLineAndAChangedOneAStep() {
        val low = List<Double?>(4) { 100.0 }
        val one = plot(low, line = 8_000.0).linePieces(GAP).single()
        assertEquals(0f, one.from, eps)
        assertEquals(400f, one.to, eps)

        for (rtl in listOf(false, true)) {
            val goals = listOf(8_000.0, 8_000.0, 4_000.0, null)
            val steps = plot(low, lines = goals, rtl = rtl)
            val pieces = steps.linePieces(GAP).sortedBy { it.run.y }
            // Half of the gap at the step is taken from each side of it.
            assertEquals(listOf(198f, 98f), pieces.map { it.to - it.from })
            assertEquals(listOf(0f, 55f), pieces.map { it.run.y })
            val (left, right) = pieces.sortedBy { it.from }
            assertEquals(4f, right.from - left.to, eps)
            // The day without a goal has no line, whichever side it stands on.
            assertNull(steps.lineY(3))
            val free = steps.middle(3)
            assertTrue(pieces.none { free in it.from..it.to })
        }
    }

    /** Whatever its length, a run is dash, space, ..., dash: no stub of a dash at either end. */
    @Test
    fun aRunStartsAndEndsWithAWholeDash() {
        for (length in listOf(3f, 10f, 41f, 98f, 100f, 137.5f, 700f)) {
            val dash = LineRun(20f, 20f + length, y = 0f).dash(usual = 4f)
            val parts = length / dash
            assertEquals("$length", parts.roundToInt().toFloat(), parts, eps)
            assertEquals("$length", 1, parts.roundToInt() % 2)
            if (length > 40f) assertEquals("$length", 4f, dash, 0.5f)
        }
    }

    /** Each day's number and bar make way for the day's own line. */
    @Test
    fun everyDayIsMeasuredByItsOwnLine() {
        val values = listOf(8_300.0, 8_300.0)
        val plot = plot(values, textWidth = 70f, lines = listOf(8_000.0, 11_000.0))
        assertEquals(plot.lineY(0)!! + 3f, plot.textSpot(0)!!.top, eps)
        assertEquals(plot.bar(1)!!.top + 3f, plot.textSpot(1)!!.top, eps)
        assertEquals(listOf(0), plot.linePieces(GAP).mapNotNull { it.bar }.distinct())
        // The highest goal counts for the height, also where no bar reaches it.
        assertEquals(0f, plot.lineY(1)!!, eps)
    }

    private companion object {
        /** Between two heights of the line, in px. */
        const val GAP = 4f
    }
}
