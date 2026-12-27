// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import android.graphics.Matrix
import android.graphics.Region
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.saltboard.core.ui.art.ArtLayer
import io.github.saltboard.core.ui.art.STEPS_BEACH_HEIGHT
import io.github.saltboard.core.ui.art.StepsBeachFootprints
import io.github.saltboard.core.ui.art.StepsBeachLayers
import io.github.saltboard.core.ui.theme.SaltboardCorners
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The beach of the steps card in its window with a round top, by its geometry: the palm with every
 * leaf, the boards and all footprints are whole in both corner styles, and each footprint lies free
 * on the dry sand.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class StepsSceneTest {
    /** The trunk, the leaves, the coconuts and the boards. */
    private val standing = StepsBeachLayers.takeLast(STANDING)
    private val sand = StepsBeachLayers[StepsBeachLayers.size - STANDING - 2]

    @Test
    fun theWindowCutsNoLeafNoBoardAndNoFootprint() {
        val density = Density(PX_PER_DP)
        val size = with(density) { StepsSceneSize.toSize() }
        val area = Region(0, 0, size.width.toInt(), size.height.toInt())
        listOf(SaltboardCorners.Circular, SaltboardCorners.Smooth).forEach { corners ->
            // The window is symmetrical, so it cuts the mirrored scene of a right-to-left language alike.
            val outline = stepsSceneWindow(corners)
                .createOutline(size, LayoutDirection.Ltr, density)
            val path = Path().apply { addOutline(outline) }.asAndroidPath()
            val window = Region().apply { setPath(path, area) }
            (standing + StepsBeachFootprints).forEachIndexed { i, layer ->
                assertTrue("${corners.style} shape $i", layer.isInside(window))
            }
        }
    }

    @Test
    fun everyFootprintLiesOnTheDrySandBesideThePalm() {
        assertEquals(FOOTPRINTS, StepsBeachFootprints.size)
        // The wet sand and the foam end where the dry sand begins.
        val dry = sand.region()
        StepsBeachFootprints.forEachIndexed { i, print ->
            assertTrue("footprint ${i + 1} on the sand", print.isInside(dry))
            (standing + (StepsBeachFootprints - print)).forEach { other ->
                val both = print.region()
                assertTrue("footprint ${i + 1}", !both.op(other.region(), Region.Op.INTERSECT))
            }
        }
    }

    @Test
    fun theTrailLeadsFromTheStartToThePalmAndGetsSmaller() {
        val prints = StepsBeachFootprints.map { it.region().bounds }
        val trunk = standing.first().region().bounds
        assertTrue(prints.zipWithNext().all { (a, b) -> a.centerX() < b.centerX() })
        assertTrue("from the first quarter", prints.first().centerX() < trunk.left / 4)
        val gap = (trunk.left - prints.last().right) / PX_PER_DP
        assertTrue("$gap dp from the last footprint to the trunk", gap in 4f..12f)
        val areas = StepsBeachFootprints.map { it.area() }
        assertTrue("$areas", areas.zipWithNext().all { (a, b) -> a > b })
    }

    /** Whatever lies under the sand at the window's edge shines through there as a hairline. */
    @Test
    fun onlyTheSandReachesTheBottomEdge() {
        val bottom = StepsBeachLayers.filter { layer ->
            layer.region().bounds.bottom >= STEPS_BEACH_HEIGHT * PX_PER_DP
        }
        assertEquals(listOf(sand), bottom)
    }

    private fun ArtLayer.path(grownBy: Float = 0f) =
        PathParser().parsePathString(d).toPath().asAndroidPath().apply {
            transform(Matrix().apply { setScale(PX_PER_DP, PX_PER_DP) })
            if (grownBy > 0f) {
                val outline = android.graphics.Path()
                android.graphics.Paint().apply {
                    style = android.graphics.Paint.Style.FILL_AND_STROKE
                    strokeWidth = 2 * grownBy * PX_PER_DP
                }.getFillPath(this, outline)
                set(outline)
            }
        }

    private fun ArtLayer.region(grownBy: Float = 0f) =
        Region().apply { setPath(path(grownBy), EVERYWHERE) }

    /** Whether the shape and [EDGE] dp around it lie in [region]. */
    private fun ArtLayer.isInside(region: Region): Boolean {
        val shape = region(grownBy = EDGE)
        assertTrue("a shape", !shape.isEmpty)
        return !shape.op(region, Region.Op.DIFFERENCE)
    }

    private fun ArtLayer.area(): Float = region().bounds.let { it.width().toFloat() * it.height() }

    private companion object {
        /** The layers in front of the shadow, which lies on the sand. */
        const val STANDING = 13

        const val FOOTPRINTS = 5
        const val PX_PER_DP = 10f

        /** Room between a shape and the edge, dp. */
        const val EDGE = 1f

        val EVERYWHERE = Region(-10_000, -10_000, 10_000, 10_000)
    }
}
