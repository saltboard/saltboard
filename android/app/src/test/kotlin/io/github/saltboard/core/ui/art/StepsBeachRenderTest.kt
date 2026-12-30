// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The pixels of [StepsBeach]: exactly the first footprints are drawn, with no trace of the others,
 * in every scene, in light and dark, and from the right in a right-to-left language; the light of
 * the scene is on that side too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w411dp-h914dp-xxhdpi",
    application = android.app.Application::class,
)
class StepsBeachRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private data class Case(
        val footprints: Int,
        val scene: BeachScene,
        val dark: Boolean,
        val direction: LayoutDirection,
    ) {
        val art get() = StepsBeachScenes.getValue(scene)
        val paints get() = if (dark) art.dark else art.light
    }

    private val prints = StepsBeachShapes.footprints

    @Test
    fun onlyTheFootprintsWalkedAreDrawn() {
        // Every number of footprints in one scene, and every scene with a few of them.
        val counts = (0..prints.size).map { it to BeachScene.Day } +
            BeachScene.entries.map { 3 to it }
        val cases = LayoutDirection.entries.flatMap { direction ->
            listOf(false, true).flatMap { dark ->
                counts.map { (count, scene) -> Case(count, scene, dark, direction) }
            }
        }
        var case by mutableStateOf(cases.first())
        compose.setContent {
            MaterialTheme(if (case.dark) darkColorScheme() else lightColorScheme()) {
                CompositionLocalProvider(LocalLayoutDirection provides case.direction) {
                    StepsBeach(
                        case.footprints,
                        case.scene,
                        Modifier.testTag(TAG)
                            .size(STEPS_BEACH_WIDTH.dp, STEPS_BEACH_HEIGHT.dp),
                    )
                }
            }
        }
        cases.forEach { next ->
            case = next
            compose.waitForIdle()
            val image = compose.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
                .copy(Bitmap.Config.ARGB_8888, false)
            val colour = next.paints.footprint as ArtPaint.Solid
            val drawn = prints.map { image.shows(it, colour, next) }
            assertEquals("$next", List(drawn.size) { it < next.footprints }, drawn)
            val moon = next.art.lights.last()
            if (next.scene == BeachScene.Night) {
                val lit = (if (next.dark) moon.dark else moon.light) as ArtPaint.Solid
                assertTrue("$next: the moon", image.shows(moon.d, lit, next))
            }
        }
    }

    /** Whether a good part of the box around [shape] has its [paint]. */
    private fun Bitmap.shows(shape: String, paint: ArtPaint.Solid, case: Case): Boolean {
        val colour = paint.argb.toInt()
        val scale = width / STEPS_BEACH_WIDTH
        val box = shape.bounds()
        val (left, right) = if (case.direction == LayoutDirection.Rtl) {
            STEPS_BEACH_WIDTH - box.right to STEPS_BEACH_WIDTH - box.left
        } else {
            box.left to box.right
        }
        val xs = (left * scale).toInt()..(right * scale).toInt()
        val ys = (box.top * scale).toInt()..(box.bottom * scale).toInt()
        val hits = ys.sumOf { y -> xs.count { x -> getPixel(x, y).isNear(colour) } }
        return hits > xs.count() * ys.count() / 4
    }

    private fun String.bounds(): RectF {
        val points = POINT.findAll(this).map { it.destructured }.toList()
        val xs = points.map { (x, _) -> x.toFloat() }
        val ys = points.map { (_, y) -> y.toFloat() }
        return RectF(xs.min(), ys.min(), xs.max(), ys.max())
    }

    private fun Int.isNear(other: Int): Boolean = listOf<(Int) -> Int>(
        Color::red,
        Color::green,
        Color::blue,
    ).all { channel -> abs(channel(this) - channel(other)) <= 2 }

    private companion object {
        const val TAG = "beach"
        val POINT = Regex("""(-?[\d.]+),(-?[\d.]+)""")
    }
}
