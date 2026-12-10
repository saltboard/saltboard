// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReferenceLabelsTest {
    private val bounds = Rect(0f, 0f, 300f, 200f)
    private val label = Size(60f, 16f)

    @Test
    fun farApartLinesKeepTheirLabelsAboveAtTheLeft() {
        val corners =
            placeReferenceLabels(listOf(150f, 60f), listOf(label, label), bounds, gap = 2f)
        assertEquals(listOf(Offset(0f, 132f), Offset(0f, 42f)), corners)
    }

    @Test
    fun closeLinesDoNotOverlap() {
        // Sleep: the 7 h goal and Garmin's sleep need (e.g. 7 h 40 min) are a few px apart.
        val corners =
            placeReferenceLabels(listOf(100f, 92f), listOf(label, label), bounds, gap = 2f)
        assertEquals(Offset(0f, 82f), corners[0])
        assertFalse(Rect(corners[0], label).overlaps(Rect(corners[1], label)))
    }

    @Test
    fun rightToLeftLayoutsStartAtTheRight() {
        val corners = placeReferenceLabels(
            listOf(150f, 60f),
            listOf(label, label),
            bounds,
            gap = 2f,
            startAtRight = true,
        )
        assertEquals(listOf(Offset(240f, 132f), Offset(240f, 42f)), corners)
    }

    @Test
    fun labelsStayInsideTheBounds() {
        val corners = placeReferenceLabels(listOf(5f, 199f), listOf(label, label), bounds, gap = 2f)
        corners.forEach { c ->
            val r = Rect(c, label)
            assertTrue("$r outside $bounds", r.top >= bounds.top && r.bottom <= bounds.bottom)
        }
    }
}
