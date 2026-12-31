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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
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
 * "Smooth corners" on real components (#42, android/docs/design.md §2.3), drawn black on white at
 * 6 px per dp: rounded rectangles (a card with the theme's `large` corners, a canvas drawing through
 * [SaltboardCorners.fillRoundRect] as in charts, a block with one corner right to left) are smooth
 * with the option on, and fully rounded elements (a button, a pill, a canvas drawing) are circular
 * with it on and off. Near each top-left corner a pixel lies between the circular arc and the
 * smooth curve, which bends earlier, up to about 3 % of the radius inside the arc: white where the
 * corner is smooth, black where it is circular.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w800dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class SmoothCornersRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun smoothCornersReachRoundedRectanglesAndNoRoundEnds() {
        val shapes = render(CornerStyle.Smooth)
        assertTrue(shapes.large is SmoothCornerShape)
        RECTANGLES.forEach { assertProbe(it, smooth = true) }
        ROUND_ENDS.forEach { assertProbe(it, smooth = false) }
    }

    @Test
    fun withTheOptionOffEveryCornerIsCircular() {
        val shapes = render(CornerStyle.Circular)
        assertEquals(saltboardShapes(DISPLAY_CORNER.dp), shapes)
        (RECTANGLES + ROUND_ENDS).forEach { assertProbe(it, smooth = false) }
    }

    private lateinit var image: Bitmap

    /** Renders the components with [style]; returns the theme's shapes. */
    private fun render(style: CornerStyle): Shapes {
        lateinit var themeShapes: Shapes
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(SCALE, 1f)) {
                SaltboardTheme(
                    darkTheme = false,
                    dynamicColor = false,
                    corners = style,
                ) {
                    themeShapes = MaterialTheme.shapes
                    val corners = SaltboardTheme.corners
                    Box(Modifier.fillMaxSize().background(Color.White).testTag(ROOT)) {
                        Column {
                            Card(
                                modifier = Modifier.size(WIDE.dp, CARD_TALL.dp).testTag(CARD),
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
                            CanvasAndPills(corners)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        image = compose.onNodeWithTag(ROOT).captureToImage().asAndroidBitmap()
        return themeShapes
    }

    /** A rounded and a fully rounded drawing, a pill, and a block mirrored right to left. */
    @Composable
    private fun CanvasAndPills(corners: SaltboardCorners) {
        Spacer(Modifier.height(GAP.dp))
        Canvas(Modifier.size(WIDE.dp, TALL.dp).testTag(CANVAS)) {
            val radius = CANVAS_RADIUS * SCALE
            corners.fillRoundRect(this, Color.Black, radius = radius)
        }
        Spacer(Modifier.height(GAP.dp))
        Canvas(Modifier.size(WIDE.dp, BUTTON.dp).testTag(CANVAS_PILL)) {
            corners.fillRoundRect(this, Color.Black, radius = size.height / 2)
        }
        Spacer(Modifier.height(GAP.dp))
        Box(
            Modifier
                .size(WIDE.dp, BUTTON.dp)
                .testTag(PILL)
                .clip(SaltboardCorners.Full)
                .background(Color.Black),
        )
        Spacer(Modifier.height(GAP.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val end = corners.shape(0.dp, CANVAS_RADIUS.dp, 0.dp, 0.dp)
            Box(
                Modifier
                    .size(WIDE.dp, TALL.dp)
                    .testTag(MIRRORED)
                    .clip(end)
                    .background(Color.Black),
            )
        }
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
        // The curve of a corner with room on both sides, also where the element has none.
        val tall = 4 * r
        val curve = topEdgeAt(SmoothCorners.outline(w, tall, RectRadii(r)), x, tall)
        assertTrue("${probe.tag}: curve $curve not clearly inside the arc $arc", curve - arc >= 2f)
        val y = (arc + curve) / 2
        val pixel = image.getPixel((bounds.left + x).toInt(), (bounds.top + y).toInt())
        val white = android.graphics.Color.red(pixel) > HALF
        assertEquals("${probe.tag} at ($x, $y): smooth=$smooth", smooth, white)
        // The middle of the shape is filled.
        val middle = image.getPixel(bounds.center.x.toInt(), bounds.center.y.toInt())
        assertTrue("${probe.tag} is not drawn", android.graphics.Color.red(middle) < HALF)
    }

    private fun boundsOf(tag: String): Rect =
        compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** The y of the outline's top edge at [x] (px), from its sampled cubics. */
    private fun topEdgeAt(outline: FloatArray, x: Float, height: Float): Float {
        val p = outlineSamples(outline)
        var best = 0f
        for (i in 2 until p.size - 1 step 2) {
            val ax = p[i - 2]
            val ay = p[i - 1]
            val bx = p[i]
            val by = p[i + 1]
            if ((ax - x) * (bx - x) > 0f || ax == bx || ay >= height / 2) continue
            best = maxOf(best, ay + (by - ay) * (x - ax) / (bx - ax))
        }
        return best
    }

    /** A component tagged [tag] whose corners are [radiusDp] (or half its height). */
    private class Probe(val tag: String, val radiusDp: Float)

    private companion object {
        const val SCALE = 6f
        const val WIDE = 120
        const val TALL = 70

        /** Room for the whole smooth curve of a card's corners. */
        const val CARD_TALL = 110

        /** The display corner where none is reported, as here; a card is 16 dp less round. */
        const val DISPLAY_CORNER = 40
        const val BUTTON = 40
        const val GAP = 10
        const val CANVAS_RADIUS = 16f
        const val HALF = 128
        const val ROOT = "root"
        const val CARD = "card"
        const val BUTTON_TAG = "button"
        const val CANVAS = "canvas"
        const val CANVAS_PILL = "canvas pill"
        const val PILL = "pill"
        const val MIRRORED = "mirrored"

        val RECTANGLES = listOf(
            // The theme's large step.
            Probe(CARD, DISPLAY_CORNER - 16f),
            Probe(CANVAS, CANVAS_RADIUS),
            Probe(MIRRORED, CANVAS_RADIUS),
        )

        /** Corners of half the height. */
        val ROUND_ENDS = listOf(BUTTON_TAG, CANVAS_PILL, PILL).map { Probe(it, BUTTON / 2f) }
    }
}
