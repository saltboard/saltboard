// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import android.graphics.Region
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.saltboard.core.ui.art.SurfMotifFull
import io.github.saltboard.core.ui.art.SurfSceneVariant
import io.github.saltboard.core.ui.art.fitPalm
import io.github.saltboard.core.ui.art.fullSunRadius
import io.github.saltboard.core.ui.theme.SaltboardCorners
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The scene of the steps card in its window with a round top, by its geometry: the palm with every
 * leaf, the island and the boards are whole in both corner styles and layout directions, and the sun
 * is not behind the trunk.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class StepsSceneTest {
    private val spec = SurfSceneVariant.Hero.spec
    private val width = StepsSceneSize.width.value
    private val horizon = StepsSceneSize.height.value * spec.horizon

    /** The points (dp in the window) of every layer of the island, back to front. */
    private val layers: List<List<Pair<Float, Float>>> = SurfMotifFull.map { layer ->
        val scale = fitPalm(spec.palmDp, horizon) / PALM_UNITS
        POINT.findAll(layer.d).map { point ->
            val (x, y) = point.destructured
            width * spec.islandX + x.toFloat() * scale to horizon + y.toFloat() * scale
        }.toList()
    }

    @Test
    fun theRoundTopCutsNoLeaf() {
        assertTrue("points", layers.size > 7 && layers.all { it.size > 2 })
        val density = Density(PX_PER_DP)
        val size = with(density) { StepsSceneSize.toSize() }
        val area = Region(0, 0, size.width.toInt(), size.height.toInt())
        val cut = listOf(SaltboardCorners.Circular, SaltboardCorners.Smooth).flatMap { corners ->
            LayoutDirection.entries.flatMap { direction ->
                val outline = stepsSceneWindow(corners).createOutline(size, direction, density)
                val path = Path().apply { addOutline(outline) }.asAndroidPath()
                val window = Region().apply { setPath(path, area) }
                layers.flatten()
                    .filterNot { (x, y) -> window.holds(x, y) }
                    .map { "${corners.style} $direction $it" }
            }
        }
        assertEquals("points at or outside the edge", emptyList<String>(), cut)
    }

    /** Whether the point and [EDGE] dp around it lie in this window. */
    private fun Region.holds(x: Float, y: Float): Boolean =
        listOf(0f to 0f, -EDGE to 0f, EDGE to 0f, 0f to -EDGE).all { (dx, dy) ->
            contains(((x + dx) * PX_PER_DP).toInt(), ((y + dy) * PX_PER_DP).toInt())
        }

    @Test
    fun theSunStandsBesideTheTrunk() {
        val sun = width * spec.sunX
        val radius = fullSunRadius(width, horizon)
        val trunk = layers[TRUNK].minOf { it.first }
        assertTrue("sun ${sun - radius} to ${sun + radius}, trunk $trunk", sun + radius < trunk)
        assertTrue("sun from ${sun - radius}", sun - radius > 0)
    }

    private companion object {
        val POINT = Regex("""(-?[\d.]+),(-?[\d.]+)""")

        /** The palm's height in the units of the motif. */
        const val PALM_UNITS = 100f

        /** The layer over the sand. */
        const val TRUNK = 1

        const val PX_PER_DP = 10f

        /** Room between a leaf and the edge, dp. */
        const val EDGE = 1f
    }
}
