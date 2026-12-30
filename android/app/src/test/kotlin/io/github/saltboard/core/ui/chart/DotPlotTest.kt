// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the dots of a [DotPlot] lie, in the plot of the narrowest phone (dp = px). */
class DotPlotTest {
    private val width = 256f
    private val height = 104f

    private fun centres(
        values: List<Double>,
        rtl: Boolean = false,
        marked: Int = values.lastIndex,
    ) = dotCentres(
        dotGrid(
            DotPlotData(values, values.min()..maxOf(values.max(), values.min() + 1), marked),
            width,
            height,
            maxPitch = 13f,
        ),
        PlotSpan(0f, width, rtl),
    )

    /** 36 months spread, in two heaps, all equal but one, and all equal. */
    private val samples = listOf(
        List(36) { 7_000.0 + it * 130 },
        List(36) { if (it % 2 == 0) 7_000.0 + it else 11_000.0 - it },
        List(35) { 0.0 } + 42.0,
        List(36) { 5.0 },
        List(12) { it.toDouble() },
    )

    @Test
    fun dotsNeverTouchAndStayInside() = samples.forEach { values ->
        val dots = centres(values)
        dots.centres.forEachIndexed { i, a ->
            assertTrue("$a", a.x in 0f..width && a.y in 0f..height)
            dots.centres.drop(i + 1).forEach { b ->
                val apart = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
                assertTrue("$apart of ${dots.pitch}", apart >= dots.pitch - 0.01)
            }
        }
    }

    @Test
    fun higherValuesLieFurtherFromTheStart() {
        val values = samples.first()
        val ltr = centres(values).centres.map { it.x }
        assertEquals(ltr.sorted(), ltr)
        val rtl = centres(values, rtl = true).centres.map { it.x }
        assertEquals(rtl.sortedDescending(), rtl)
        ltr.zip(rtl).forEach { (a, b) -> assertTrue(abs(a + b - width) < 0.01) }
    }

    /** Its line comes from above, so nothing stands on it. */
    @Test
    fun theMarkedDotIsOnTopOfItsStack() {
        val dots = centres(List(8) { 5.0 }, marked = 2)
        assertEquals(dots.centres.minOf { it.y }, dots.centres[2].y)
    }

    @Test
    fun aTapFindsTheNearestDot() {
        val dots = centres(samples.first())
        dots.centres.forEachIndexed { i, centre ->
            assertEquals(i, dots.nearest(centre.copy(x = centre.x + 2, y = centre.y - 2)))
        }
        assertEquals("a corner is a target too", 35, dots.nearest(Offset(width, height)))
    }
}
