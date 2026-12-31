// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The corner source (#42, android/docs/design.md §2.3): circular corners are exactly the shapes the
 * app drew without the option, smooth corners keep every corner size, and the M3 operations on
 * corner-based shapes (`copy`, `lerp`) keep the style.
 */
class SaltboardCornersTest {
    private val circular = SaltboardCorners.Circular
    private val smooth = SaltboardCorners.Smooth
    private val scale = saltboardShapes(displayCorner = 40.dp)

    @Test
    fun circularCornersAreTheRoundedCornerShapesOfBefore() {
        assertEquals(RoundedCornerShape(16.dp), circular.shape(16.dp))
        assertEquals(
            RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            circular.shape(28.dp, 28.dp, 0.dp, 0.dp),
        )
        assertEquals(RoundedCornerShape(percent = 50), SaltboardCorners.Full)
        assertEquals(scale, circular.follow(scale))
        assertEquals(scale, circular.follow(smooth.follow(scale)))
        assertSame(CircleShape, circular.follow(CircleShape))
        assertEquals(RoundedCornerShape(4.dp), scale.extraSmall)
        assertEquals(RoundedCornerShape(24.dp), scale.large)
    }

    @Test
    fun smoothCornersKeepEveryCornerSize() {
        assertEquals(
            SmoothCornerShape(
                CornerSize(16.dp),
                CornerSize(16.dp),
                CornerSize(16.dp),
                CornerSize(16.dp),
            ),
            smooth.shape(16.dp),
        )
        val followed = smooth.follow(scale)
        steps(scale).zip(steps(followed)).forEach { (before, after) ->
            assertTrue("$after is not smooth", after is SmoothCornerShape)
            assertEquals(before.topStart, after.topStart)
            assertEquals(before.topEnd, after.topEnd)
            assertEquals(before.bottomEnd, after.bottomEnd)
            assertEquals(before.bottomStart, after.bottomStart)
        }
    }

    @Test
    fun followRebuildsRoundedShapesAndLeavesOthers() {
        assertEquals(smooth.shape(8.dp), smooth.follow(RoundedCornerShape(8.dp)))
        assertEquals(RoundedCornerShape(8.dp), circular.follow(smooth.shape(8.dp)))
        assertSame(RectangleShape, smooth.follow(RectangleShape))
        val already = smooth.shape(8.dp)
        assertSame(already, smooth.follow(already))
    }

    @Test
    fun copyAndLerpStaySmooth() {
        val sheet = smooth.shape(28.dp).copy(
            bottomStart = CornerSize(0.dp),
            bottomEnd = CornerSize(0.dp),
        )
        assertEquals(smooth.shape(28.dp, 28.dp, 0.dp, 0.dp), sheet)
        val halfway = smooth.shape(20.dp).lerp(smooth.shape(8.dp), 0.5f)
        assertTrue(halfway is SmoothCornerShape)
        val size = Size(100f, 40f)
        val density = Density(1f)
        assertEquals(14f, (halfway as SmoothCornerShape).topStart.toPx(size, density), 0.001f)
        assertNull(smooth.shape(20.dp).lerp(RoundedCornerShape(8.dp), 0.5f))
    }

    @Test
    fun cardsFollowTheDisplayCornerWithinTheirBounds() {
        fun card(display: Int) = saltboardShapes(display.dp).large
        assertEquals(RoundedCornerShape(24.dp), card(40))
        assertEquals(RoundedCornerShape(20.dp), card(0))
        assertEquals(RoundedCornerShape(32.dp), card(60))
        assertEquals(RoundedCornerShape(12.dp), scale.medium)
        assertEquals(RoundedCornerShape(32.dp), scale.extraLarge)
    }

    @Test
    fun theStyleIsPickedByName() {
        assertSame(circular, SaltboardCorners.of(CornerStyle.Circular))
        assertSame(smooth, SaltboardCorners.of(CornerStyle.Smooth))
        assertTrue(smooth.isSmooth)
    }

    private fun steps(shapes: Shapes) = listOf(
        shapes.extraSmall,
        shapes.small,
        shapes.medium,
        shapes.large,
        shapes.extraLarge,
        shapes.largeIncreased,
        shapes.extraLargeIncreased,
        shapes.extraExtraLarge,
    )
}
