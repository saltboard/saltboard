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
import io.github.saltboard.core.ui.art.BeachScene
import io.github.saltboard.core.ui.art.STEPS_BEACH_HEIGHT
import io.github.saltboard.core.ui.art.StepsBeachScenes
import io.github.saltboard.core.ui.art.StepsBeachShapes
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
 * on the dry sand. The lights of every scene are whole too, and lie free in the sky.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class StepsSceneTest {
    /** The trunk, the leaves, the coconuts and the boards. */
    private val standing = StepsBeachShapes.standing
    private val sand = StepsBeachShapes.ground[SAND]
    private val prints = StepsBeachShapes.footprints

    @Test
    fun theWindowCutsNoLeafNoBoardAndNoFootprint() {
        windows { window, corners ->
            (standing + prints).forEachIndexed { i, shape ->
                assertTrue("$corners shape $i", shape.isInside(window))
            }
        }
    }

    @Test
    fun theSunTheMoonAndTheStarsAreWholeAndBesideThePalm() {
        windows { window, corners ->
            StepsBeachScenes.forEach { (scene, art) ->
                art.lights.forEach { light ->
                    assertTrue("$corners $scene", light.d.isInside(window))
                    standing.forEach { assertTrue("$scene", !light.d.region(EDGE).meets(it)) }
                }
            }
        }
    }

    /** The stars, the disc of the moon and its lit part: no star shines through the dark part. */
    @Test
    fun theStarsStandInTheSkyAndNotBehindTheMoon() {
        val (stars, disc, lit) = StepsBeachScenes.getValue(BeachScene.Night).lights
        assertTrue("on the moon", !stars.d.region(EDGE).meets(disc.d))
        StepsBeachShapes.sea.forEach { assertTrue("on the sea", !stars.d.region(EDGE).meets(it)) }
        assertTrue(
            "the lit part is on the disc",
            !lit.d.region().op(disc.d.region(EDGE), Region.Op.DIFFERENCE),
        )
    }

    @Test
    fun theReflectionLiesOnTheWaterRightUnderItsLight() {
        val land = StepsBeachShapes.ground + standing
        StepsBeachScenes.forEach { (scene, art) ->
            val glint = art.glint.d.region()
            // The sun, or the whole disc of the moon behind its lit part.
            val light = art.lights[if (scene == BeachScene.Night) 1 else art.lights.lastIndex]
                .d.region().bounds
            assertEquals("$scene", light.exactCenterX(), glint.bounds.exactCenterX(), PX_PER_DP / 2)
            land.forEach { assertTrue("$scene", !glint.meets(it)) }
        }
    }

    /** On the dry sand, away from the light, and clear of all footprints, also those to come. */
    @Test
    fun theShadowsLieOnTheSandAndOnNoFootprint() {
        val dry = sand.region()
        windows { window, corners ->
            StepsBeachScenes.forEach { (scene, art) ->
                assertTrue("$corners $scene", art.shadow.d.isInside(window))
            }
        }
        StepsBeachScenes.forEach { (scene, art) ->
            assertTrue("$scene on the sand", art.shadow.d.isInside(dry))
            prints.forEachIndexed { i, print ->
                val free = !art.shadow.d.region(EDGE).meets(print)
                assertTrue("$scene, footprint ${i + 1}", free)
            }
            val shadow = art.shadow.d.region().bounds
            val foot = standing.first().region().bounds
            val towardsTheLight = foot.left - shadow.left
            val away = shadow.right - foot.left
            assertTrue("$scene", away > 2 * towardsTheLight)
        }
    }

    /** Calls [check] with the window in both corner styles. */
    private fun windows(check: (Region, String) -> Unit) {
        val density = Density(PX_PER_DP)
        val size = with(density) { StepsSceneSize.toSize() }
        val area = Region(0, 0, size.width.toInt(), size.height.toInt())
        listOf(SaltboardCorners.Circular, SaltboardCorners.Smooth).forEach { corners ->
            // The window is symmetrical, so it cuts the mirrored scene of a right-to-left language
            // alike.
            val outline = stepsSceneWindow(corners)
                .createOutline(size, LayoutDirection.Ltr, density)
            val path = Path().apply { addOutline(outline) }.asAndroidPath()
            val window = Region().apply { setPath(path, area) }
            check(window, "${corners.style}")
        }
    }

    @Test
    fun everyFootprintLiesOnTheDrySandBesideThePalm() {
        assertEquals(FOOTPRINTS, prints.size)
        // The wet sand and the foam end where the dry sand begins.
        val dry = sand.region()
        prints.forEachIndexed { i, print ->
            assertTrue("footprint ${i + 1} on the sand", print.isInside(dry))
            (standing + (prints - print)).forEach { other ->
                assertTrue("footprint ${i + 1}", !print.region().meets(other))
            }
        }
    }

    @Test
    fun theTrailLeadsFromTheStartToThePalmAndGetsSmaller() {
        val bounds = prints.map { it.region().bounds }
        val trunk = standing.first().region().bounds
        assertTrue(bounds.zipWithNext().all { (a, b) -> a.centerX() < b.centerX() })
        assertTrue("from the first quarter", bounds.first().centerX() < trunk.left / 4)
        val gap = (trunk.left - bounds.last().right) / PX_PER_DP
        assertTrue("$gap dp from the last footprint to the trunk", gap in 4f..12f)
        val areas = prints.map { it.area() }
        assertTrue("$areas", areas.zipWithNext().all { (a, b) -> a > b })
    }

    /** Whatever lies under the sand at the window's edge shines through there as a hairline. */
    @Test
    fun onlyTheSandReachesTheBottomEdge() {
        val shapes = with(StepsBeachShapes) { listOf(sky) + sea + ground + standing }
        val bottom = shapes.filter { shape ->
            shape.region().bounds.bottom >= STEPS_BEACH_HEIGHT * PX_PER_DP
        }
        assertEquals(listOf(sand), bottom)
    }

    private fun String.path(grownBy: Float = 0f) =
        PathParser().parsePathString(this).toPath().asAndroidPath().apply {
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

    private fun String.region(grownBy: Float = 0f) =
        Region().apply { setPath(path(grownBy), EVERYWHERE) }

    private fun Region.meets(shape: String): Boolean =
        Region(this).op(shape.region(), Region.Op.INTERSECT)

    /** Whether the shape and [EDGE] dp around it lie in [region]. */
    private fun String.isInside(region: Region): Boolean {
        val shape = region(grownBy = EDGE)
        assertTrue("a shape", !shape.isEmpty)
        return !shape.op(region, Region.Op.DIFFERENCE)
    }

    private fun String.area(): Float = region().bounds.let { it.width().toFloat() * it.height() }

    private companion object {
        /** In the ground: after the foam and the wet sand. */
        const val SAND = 2

        const val FOOTPRINTS = 5
        const val PX_PER_DP = 10f

        /** Room between a shape and the edge, dp. */
        const val EDGE = 1f

        val EVERYWHERE = Region(-10_000, -10_000, 10_000, 10_000)
    }
}
