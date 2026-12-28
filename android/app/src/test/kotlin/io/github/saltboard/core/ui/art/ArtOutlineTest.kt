// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The app draws the relative steps of the generated shapes where the generator means them: a ring
 * starts from the last point of the ring before it, and the steps add up without drifting away.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ArtOutlineTest {
    @Test
    fun theParsedPathOfEveryLayerCoversItsRings() {
        val layers = SportMotif.entries.flatMap { motif ->
            SceneSetting.entries.flatMap { sportArtScene(motif, it).layers }
        }.distinctBy { it.d }
        assertTrue("shapes of several rings", layers.any { it.rings().size > 1 })
        layers.forEach { layer ->
            val points = layer.rings().flatten()
            val expected = Rect(
                points.minOf { it.x },
                points.minOf { it.y },
                points.maxOf { it.x },
                points.maxOf { it.y },
            )
            val drawn = PathParser().parsePathString(layer.d).toPath().getBounds()
            assertTrue("$drawn, not $expected: ${layer.d.take(60)}", drawn.isNear(expected))
        }
    }

    private fun Rect.isNear(other: Rect) = abs(left - other.left) < TOLERANCE &&
        abs(top - other.top) < TOLERANCE &&
        abs(right - other.right) < TOLERANCE &&
        abs(bottom - other.bottom) < TOLERANCE

    private companion object {
        /** A twentieth of a unit: less than a quarter of a pixel in the largest share image. */
        const val TOLERANCE = 0.05f
    }
}
