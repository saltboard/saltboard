// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Geometry of the tab bar's springy selection lens (docs/floating-bar.md 2). */
class SelectionLensTest {
    private val item = 100f
    private val bar = 500f
    private val cap = 4f

    private fun shape(raw: LensSpan, target: LensSpan, direction: Int, stretchCap: Float = 30f) =
        SelectionLens.shaped(raw, target, direction, cap, stretchCap)

    private fun tab(index: Int) = SelectionLens.resting(index, item)

    @Test
    fun restsOnItsTab() {
        assertEquals(LensSpan(0f, 100f), tab(0))
        assertEquals(LensSpan(300f, 400f), tab(3))
    }

    @Test
    fun nearestTabFollowsTheFingerAndClampsAtTheEnds() {
        assertEquals(0, SelectionLens.nearestTab(10f, item, 5))
        assertEquals(1, SelectionLens.nearestTab(150f, item, 5))
        assertEquals(2, SelectionLens.nearestTab(200f, item, 5))
        assertEquals(4, SelectionLens.nearestTab(499f, item, 5))
        assertEquals(0, SelectionLens.nearestTab(-40f, item, 5))
        assertEquals(4, SelectionLens.nearestTab(900f, item, 5))
        assertEquals(0, SelectionLens.nearestTab(50f, 0f, 5))
        assertEquals(0, SelectionLens.nearestTab(50f, item, 0))
    }

    @Test
    fun exactlyOneTabIsHighlightedAndItSwitchesHalfway() {
        // Sliding from tab 0 to tab 3: tab 0 until the centre crosses into tab 1, and so on.
        assertEquals(0, SelectionLens.highlightedTab(LensSpan(0f, 100f), item, 5))
        assertEquals(0, SelectionLens.highlightedTab(LensSpan(49f, 149f), item, 5))
        assertEquals(1, SelectionLens.highlightedTab(LensSpan(50f, 150f), item, 5))
        assertEquals(1, SelectionLens.highlightedTab(LensSpan(149f, 249f), item, 5))
        // A stretched lens switches by its centre, not by its start.
        assertEquals(1, SelectionLens.highlightedTab(LensSpan(40f, 162f), item, 5))
        // Resting on every tab highlights that tab.
        for (index in 0 until 5) {
            assertEquals(index, SelectionLens.highlightedTab(tab(index), item, 5))
        }
    }

    @Test
    fun draggedLensKeepsItsWidthUnderTheFingerAndStaysInside() {
        val mid = SelectionLens.dragging(250f, item, 5)
        assertEquals(250f, mid.center, 0.001f)
        assertEquals(item, mid.width, 0.001f)
        val left = SelectionLens.dragging(-50f, item, 5)
        assertEquals(LensSpan(0f, item), left)
        val right = SelectionLens.dragging(700f, item, 5)
        assertEquals(LensSpan(bar - item, bar), right)
    }

    @Test
    fun overshootIsSoftAndNeverExceedsTheCap() {
        // Before the target (in the direction of travel) the edge is drawn as it is.
        assertEquals(290f, SelectionLens.softOvershoot(290f, 300f, 1, cap), 0f)
        assertEquals(310f, SelectionLens.softOvershoot(310f, 300f, -1, cap), 0f)
        // Just past it the edge follows the spring almost 1:1.
        assertEquals(300.5f, SelectionLens.softOvershoot(300.5f, 300f, 1, cap), 0.01f)
        // Far past it, the overshoot approaches the cap and never exceeds it, in either direction.
        for (excess in listOf(1f, 3f, 8f, 40f, 400f)) {
            val ahead = SelectionLens.softOvershoot(300f + excess, 300f, 1, cap) - 300f
            val back = 300f - SelectionLens.softOvershoot(300f - excess, 300f, -1, cap)
            assertTrue("$excess -> $ahead", ahead > 0f && ahead <= cap && ahead <= excess)
            assertEquals(ahead, back, 0.0001f)
        }
        // A larger spring overshoot never draws less far (monotonic), so the lens never jerks.
        val drawn = (1..50).map { SelectionLens.softOvershoot(300f + it, 300f, 1, cap) }
        assertEquals(drawn.sorted(), drawn)
        // Without a direction (the lens settles where it is) both sides are limited.
        assertEquals(304f, SelectionLens.softOvershoot(900f, 300f, 0, cap), 0.01f)
        assertEquals(296f, SelectionLens.softOvershoot(-900f, 300f, 0, cap), 0.01f)
    }

    @Test
    fun stretchIsCappedAtTwelvePercentAndTheDpCap() {
        // 12 % of the 100 px resting width is the limit while it is below the px cap.
        assertEquals(112f, shape(LensSpan(0f, 400f), tab(3), 1).width, 0.001f)
        // The px cap wins when it is smaller.
        assertEquals(106f, shape(LensSpan(0f, 400f), tab(3), 1, stretchCap = 6f).width, 0.001f)
        // A small stretch stays as it is.
        assertEquals(LensSpan(195f, 300f), shape(LensSpan(195f, 300f), tab(3), 1))
    }

    @Test
    fun lensNeverNarrowsBelowNinetyPercent() {
        // The leading edge springs back while the trailing edge overshoots.
        assertEquals(90f, shape(LensSpan(203f, 280f), tab(2), 1).width, 0.001f)
    }

    @Test
    fun drawnLensNeverGoesFurtherPastTheTargetThanTheCap() {
        val target = tab(2)
        val raws = (-200..600 step 7).map { it.toFloat() }
        val spans = raws.flatMap { start ->
            raws.filter { it >= start }.map { LensSpan(start, it) }
        }
        for (direction in -1..1) {
            for (raw in spans) {
                val drawn = shape(raw, target, direction)
                val message = "$direction $raw -> $drawn"
                val endInside = direction < 0 || drawn.end <= target.end + cap + 0.001f
                val startInside = direction > 0 || drawn.start >= target.start - cap - 0.001f
                assertTrue(message, endInside && startInside && drawn.end >= drawn.start)
            }
        }
    }

    @Test
    fun releaseVelocityOnlyCarriesTheLensTowardsItsTarget() {
        // A finger still moving away from the chosen tab adds no swing past it.
        assertEquals(0f, SelectionLens.towardTarget(-2000f, 1), 0f)
        assertEquals(0f, SelectionLens.towardTarget(1500f, -1), 0f)
        // Moving towards it, the lens keeps the finger's speed.
        assertEquals(2000f, SelectionLens.towardTarget(2000f, 1), 0f)
        assertEquals(-1500f, SelectionLens.towardTarget(-1500f, -1), 0f)
        // Already on the target (both sides softly limited): the speed stays.
        assertEquals(800f, SelectionLens.towardTarget(800f, 0), 0f)
    }

    @Test
    fun travelDirectionFollowsTheCentre() {
        assertEquals(1, SelectionLens.travelDirection(tab(1), tab(3)))
        assertEquals(-1, SelectionLens.travelDirection(tab(3), tab(1)))
        assertEquals(0, SelectionLens.travelDirection(tab(1), tab(1)))
    }

    @Test
    fun rtlMirrorsDrawingAndPointerReading() {
        // In RTL the first tab is on the right: tab 0 is drawn 400..500 px from the left.
        assertEquals(LensSpan(400f, 500f), SelectionLens.toPhysical(tab(0), bar, rtl = true))
        assertEquals(LensSpan(100f, 200f), SelectionLens.toPhysical(tab(1), bar, rtl = false))
        // A finger 30 px from the left is on the last tab in RTL and on the first in LTR.
        val rtlX = SelectionLens.toStartAxis(30f, bar, rtl = true)
        assertEquals(4, SelectionLens.nearestTab(rtlX, item, 5))
        val ltrX = SelectionLens.toStartAxis(30f, bar, rtl = false)
        assertEquals(0, SelectionLens.nearestTab(ltrX, item, 5))
        // The mapping is its own inverse, so drawing and reading agree.
        assertEquals(30f, SelectionLens.toStartAxis(rtlX, bar, rtl = true), 0f)
        // A stretched, overshooting lens travelling to the start mirrors as a whole and stays
        // within the cap past the right end of the bar.
        val shaped = shape(LensSpan(-10f, 105f), tab(0), -1)
        val mirrored = SelectionLens.toPhysical(shaped, bar, rtl = true)
        assertEquals(bar - shaped.end, mirrored.start, 0f)
        assertEquals(shaped.width, mirrored.width, 0.001f)
        assertTrue(mirrored.end <= bar + cap)
    }
}
