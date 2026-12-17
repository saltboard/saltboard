// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Smooth corners" on real components (#42, android/docs/design.md §2.3): a card with the theme's
 * `large` corners, a button with the app's button shapes and a canvas drawing through
 * [SaltboardCorners.fillRoundRect] (charts, the tab bar's lens) are drawn black on white at 6 px
 * per dp. Near each top-left corner a pixel lies between the circular arc and the smooth curve,
 * where the smooth corner (which bends earlier, up to about 3 % of the radius inside the arc) is
 * already outside: with the option on it is white, with it off black, as it was before.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w800dp-h1600dp-mdpi",
    application = android.app.Application::class,
)
class SmoothCornersRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun smoothCornersReachTheCardTheButtonAndTheCanvas() {
        val shapes = render(CornerStyle.Smooth)
        assertTrue(shapes.large is SmoothCornerShape)
        PROBED.forEach { assertProbe(it, smooth = true) }
    }

    @Test
    fun withTheOptionOffNothingChanges() {
        val shapes = render(CornerStyle.Circular)
        assertEquals(SaltboardShapes, shapes)
        PROBED.forEach { assertProbe(it, smooth = false) }
    }

    private lateinit var image: Bitmap

    /** Renders the three components with [style]; returns the theme's shapes. */
    private fun render(style: CornerStyle): Shapes {
        lateinit var themeShapes: Shapes
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(SCALE, 1f)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false, corners = style) {
                    themeShapes = MaterialTheme.shapes
                    val corners = SaltboardTheme.corners
                    Box(Modifier.fillMaxSize().background(Color.White).testTag(ROOT)) {
                        Column {
                            Card(
                                modifier = Modifier.size(WIDE.dp, TALL.dp).testTag(CARD),
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = Color.Black),
                            ) {}
                            Spacer(Modifier.height(GAP.dp))
                            Button(
                                onClick = {},
                                shapes = saltboardButtonShapes(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                                modifier = Modifier.size(WIDE.dp, BUTTON.dp).testTag(BUTTON_TAG),
                            ) {}
                            Spacer(Modifier.height(GAP.dp))
                            Canvas(Modifier.size(WIDE.dp, TALL.dp).testTag(CANVAS)) {
                                val radius = CANVAS_RADIUS * SCALE
                                corners.fillRoundRect(this, Color.Black, radius = radius)
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        image = compose.onNodeWithTag(ROOT).captureToImage().asAndroidBitmap()
        return themeShapes
    }

    /**
     * At three quarters of the radius from the corner along the top edge, the pixel halfway
     * between the circular arc and the smooth curve: white when the smooth corner is drawn,
     * black when the circular one is.
     */
    private fun assertProbe(probe: Probe, smooth: Boolean) {
        val bounds = boundsOf(probe.tag)
        val w = bounds.width
        val h = bounds.height
        val r = minOf(probe.radiusDp * SCALE, minOf(w, h) / 2)
        val x = 0.75f * r
        val arc = r - sqrt(r * r - (r - x) * (r - x))
        val curve = topEdgeAt(SmoothCorners.outline(w, h, RectRadii(r)), x, h)
        assertTrue("${probe.tag}: curve $curve not clearly inside the arc $arc", curve - arc >= 2f)
        val y = (arc + curve) / 2
        val pixel = image.getPixel((bounds.left + x).toInt(), (bounds.top + y).toInt())
        val white = android.graphics.Color.red(pixel) > HALF
        assertEquals("${probe.tag} at ($x, $y): smooth=$smooth", smooth, white)
        // The middle of the shape is filled in both styles.
        val middle = image.getPixel(bounds.center.x.toInt(), bounds.center.y.toInt())
        assertTrue("${probe.tag} is not drawn", android.graphics.Color.red(middle) < HALF)
    }

    private fun boundsOf(tag: String): Rect =
        compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** The y of the outline's top edge at [x] (px), from its cubics. */
    private fun topEdgeAt(outline: FloatArray, x: Float, height: Float): Float {
        var best = 0f
        var o = 0
        while (o + SmoothCorners.FLOATS_PER_CUBIC <= outline.size) {
            var prev: Pair<Float, Float>? = null
            for (s in 0..SAMPLES) {
                val t = s / SAMPLES.toFloat()
                val u = 1 - t
                val px = u * u * u * outline[o] + 3 * u * u * t * outline[o + 2] +
                    3 * u * t * t * outline[o + 4] + t * t * t * outline[o + 6]
                val py = u * u * u * outline[o + 1] + 3 * u * u * t * outline[o + 3] +
                    3 * u * t * t * outline[o + 5] + t * t * t * outline[o + 7]
                prev?.let { (ax, ay) ->
                    if ((ax - x) * (px - x) <= 0f && ax != px && ay < height / 2) {
                        best = maxOf(best, ay + (py - ay) * (x - ax) / (px - ax))
                    }
                }
                prev = px to py
            }
            o += SmoothCorners.FLOATS_PER_CUBIC
        }
        return best
    }

    /** A component tagged [tag] whose corners are [radiusDp] (or half its height). */
    private class Probe(val tag: String, val radiusDp: Float)

    private companion object {
        const val SCALE = 6f
        const val WIDE = 120
        const val TALL = 70
        const val BUTTON = 40
        const val GAP = 10
        const val CANVAS_RADIUS = 16f
        const val HALF = 128
        const val SAMPLES = 64
        const val ROOT = "root"
        const val CARD = "card"
        const val BUTTON_TAG = "button"
        const val CANVAS = "canvas"

        val PROBED = listOf(
            // The theme's large step: 16 dp.
            Probe(CARD, 16f),
            // A capsule: half the button's height.
            Probe(BUTTON_TAG, BUTTON / 2f),
            Probe(CANVAS, CANVAS_RADIUS),
        )
    }
}
