// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import org.junit.Assert.assertEquals
import org.junit.Test

/** Chart x mapping in both reading directions (docs/ux-i18n.md 2.2). */
class PlotSpanTest {
    private val ltr = PlotSpan.of(totalWidth = 120f, axisWidth = 20f, rtl = false)
    private val rtl = PlotSpan.of(totalWidth = 120f, axisWidth = 20f, rtl = true)

    @Test
    fun theValueAxisSitsAtTheEndEdge() {
        assertEquals(PlotSpan(0f, 100f, rtl = false), ltr)
        assertEquals(PlotSpan(20f, 120f, rtl = true), rtl)
        // Labels 10 px wide, 4 px from the plot: right of it in LTR, left of it in RTL.
        assertEquals(104f, ltr.axisLabelX(10f, 4f), 0f)
        assertEquals(6f, rtl.axisLabelX(10f, 4f), 0f)
    }

    @Test
    fun timeRunsFromTheStartEdge() {
        assertEquals(0f, ltr.xAt(0f), 0f)
        assertEquals(100f, ltr.xAt(1f), 0f)
        assertEquals(25f, ltr.xAt(0.25f), 0f)
        assertEquals(120f, rtl.xAt(0f), 0f)
        assertEquals(20f, rtl.xAt(1f), 0f)
        assertEquals(95f, rtl.xAt(0.25f), 0f)
        assertEquals(0f, ltr.start, 0f)
        assertEquals(120f, rtl.start, 0f)
    }

    @Test
    fun tapsMapBackToTheSameFraction() {
        for (f in listOf(0f, 0.1f, 0.5f, 0.9f, 1f)) {
            assertEquals(f, ltr.fractionAt(ltr.xAt(f)), 1e-5f)
            assertEquals(f, rtl.fractionAt(rtl.xAt(f)), 1e-5f)
        }
        // Outside the plot: clamped.
        assertEquals(1f, ltr.fractionAt(500f), 0f)
        assertEquals(0f, rtl.fractionAt(500f), 0f)
    }

    @Test
    fun theFirstSlotIsAtTheStart() {
        // 4 slots of 25 px: a tap at the far left is the first day in LTR, the last in RTL.
        assertEquals(0, ltr.slotAt(5f, 4))
        assertEquals(3, rtl.slotAt(25f, 4))
        assertEquals(0, rtl.slotAt(115f, 4))
        assertEquals(3, ltr.slotAt(100f, 4))
        assertEquals(0, ltr.slotAt(50f, 0))
    }

    @Test
    fun startLabelsAndStretches() {
        assertEquals(0f, ltr.startLabelX(30f), 0f)
        assertEquals(90f, rtl.startLabelX(30f), 0f)
        assertEquals(25f to 50f, ltr.between(0.25f, 0.5f))
        assertEquals(70f to 95f, rtl.between(0.25f, 0.5f))
    }

    @Test
    fun aNarrowCanvasKeepsTheMinimumPlotWidth() {
        val span = PlotSpan.of(totalWidth = 100f, axisWidth = 80f, rtl = true, minPlotWidth = 50f)
        assertEquals(PlotSpan(50f, 100f, rtl = true), span)
    }
}
