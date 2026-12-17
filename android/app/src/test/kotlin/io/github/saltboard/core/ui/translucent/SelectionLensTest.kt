// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.material3.MotionScheme
import io.github.saltboard.core.ui.motion.softOvershoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Geometry of the tab bar's springy selection lens (docs/translucent-bars.md 2). */
class SelectionLensTest {
    private val item = 100f
    private val bar = 500f
    private val cap = 4f

    private fun shape(raw: LensSpan, target: LensSpan, direction: Int, maxStretch: Float = 12f) =
        SelectionLens.shaped(raw, target, direction, cap, maxStretch)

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
    fun stretchIsCappedAtTheMaximum() {
        assertEquals(112f, shape(LensSpan(0f, 400f), tab(3), 1).width, 0.001f)
        assertEquals(106f, shape(LensSpan(0f, 400f), tab(3), 1, maxStretch = 6f).width, 0.001f)
        // A small stretch stays as it is.
        assertEquals(LensSpan(195f, 300f), shape(LensSpan(195f, 300f), tab(3), 1))
    }

    @Test
    fun aJumpToTheNextTabStretchesMoreThanALongerJump() {
        // 100 px tabs, 24 / 16 px caps: the fraction wins (24 % and 16 %).
        assertEquals(24f, SelectionLens.maxStretch(item, 1, 30f, 30f), 0.001f)
        assertEquals(16f, SelectionLens.maxStretch(item, 2, 30f, 30f), 0.001f)
        assertEquals(16f, SelectionLens.maxStretch(item, 4, 30f, 30f), 0.001f)
        // The px caps win when they are smaller.
        assertEquals(20f, SelectionLens.maxStretch(item, 1, 20f, 10f), 0.001f)
        assertEquals(10f, SelectionLens.maxStretch(item, 3, 20f, 10f), 0.001f)
        // The limits docs/translucent-bars.md names.
        assertEquals(0.24f, SelectionLens.SHORT_STRETCH_FRACTION, 0f)
        assertEquals(0.16f, SelectionLens.LONG_STRETCH_FRACTION, 0f)
        assertEquals(1, SelectionLens.jumpTabs(tab(1), tab(2), item))
        assertEquals(3, SelectionLens.jumpTabs(tab(4), tab(1), item))
        assertEquals(0, SelectionLens.jumpTabs(tab(2), tab(2), item))
    }

    @Test
    fun overshootStopsBeforeTheNextLabelAndAtTheBarsEnds() {
        // Inside the bar: the room before the neighbouring tab's label.
        assertEquals(8.4f, SelectionLens.overshootCap(2, 5, 1, 8.4f, 4f), 0f)
        assertEquals(8.4f, SelectionLens.overshootCap(1, 5, -1, 8.4f, 4f), 0f)
        // Past the last tab travelling to the end, past the first travelling to the start: the
        // bar's inner padding.
        assertEquals(4f, SelectionLens.overshootCap(4, 5, 1, 8.4f, 4f), 0f)
        assertEquals(4f, SelectionLens.overshootCap(0, 5, -1, 8.4f, 4f), 0f)
        // Settling on an end tab in place: both sides are limited, so the end wins.
        assertEquals(4f, SelectionLens.overshootCap(0, 5, 0, 8.4f, 4f), 0f)
        // The first tab, travelling to the end, overshoots towards tab 1's label.
        assertEquals(8.4f, SelectionLens.overshootCap(0, 5, 1, 8.4f, 4f), 0f)
        // Never less than the end cap.
        assertEquals(4f, SelectionLens.overshootCap(2, 5, 1, 2f, 4f), 0f)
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
    fun releaseCarriesTheLensTowardsItsTargetAtLeastAtTheMinimumSpeed() {
        val min = 400f
        // Moving towards the target faster than the minimum: the finger's speed.
        assertEquals(2000f, SelectionLens.releaseVelocity(2000f, 1, min), 0f)
        assertEquals(-1500f, SelectionLens.releaseVelocity(-1500f, -1, min), 0f)
        // Slower, still or moving away: the minimum, towards the target, never away from it.
        assertEquals(400f, SelectionLens.releaseVelocity(100f, 1, min), 0f)
        assertEquals(400f, SelectionLens.releaseVelocity(0f, 1, min), 0f)
        assertEquals(400f, SelectionLens.releaseVelocity(-2000f, 1, min), 0f)
        assertEquals(-400f, SelectionLens.releaseVelocity(1500f, -1, min), 0f)
        // Already on the target (both sides softly limited): the finger's direction decides.
        assertEquals(800f, SelectionLens.releaseVelocity(800f, 0, min), 0f)
        assertEquals(-400f, SelectionLens.releaseVelocity(-50f, 0, min), 0f)
        assertEquals(0f, SelectionLens.releaseVelocity(0f, 0, min), 0f)
    }

    /**
     * A finger that stops on its tab still sees the lens bounce: at the minimum release speed
     * the scheme's fast spatial spring (the leading edge's) overshoots about 5 dp through the soft
     * limit of a typical label inset (8.4 dp). 1 px = 1 dp here.
     */
    @Test
    fun aReleaseAtTheMinimumSpeedBouncesVisibly() {
        val velocity = SelectionLens.releaseVelocity(0f, 1, SelectionLens.ReleaseMinSpeed.value)
        val spring = TargetBasedAnimation(
            MotionScheme.expressive().fastSpatialSpec<Float>(),
            Float.VectorConverter,
            initialValue = 0f,
            targetValue = 0f,
            initialVelocity = velocity,
        )
        val peak = (0..FRAMES).maxOf { spring.getValueFromNanos(it * FRAME_NANOS) }
        val drawn = softOvershoot(peak, 0f, 1, 8.4f)
        assertTrue("bounce of $drawn dp", drawn in 4f..8.4f)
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

    private companion object {
        const val FRAMES = 60
        const val FRAME_NANOS = 16_000_000L
    }
}
