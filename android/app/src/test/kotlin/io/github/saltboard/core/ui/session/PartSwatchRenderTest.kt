// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The swatch of a part shows whole dashes and dots, so it reads as the line on the map (#417). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "xxhdpi")
class PartSwatchRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun everySwatchHoldsWholeMarks() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    for (scale in SCALES) {
                        val density = Density(LocalDensity.current.density, scale)
                        CompositionLocalProvider(LocalDensity provides density) {
                            repeat(4) { i ->
                                PartSwatch(i, Modifier.testTag("$scale-$i").background(Color.White))
                            }
                        }
                    }
                }
            }
        }
        for (scale in SCALES) {
            assertEquals("solid", 1, marks("$scale-0").size)
            val dashes = marks("$scale-1")
            assertEquals("dashes: $dashes", 2, dashes.size)
            assertNear(dashes[0], dashes[1])
            val dots = marks("$scale-2")
            assertEquals("dots: $dots", 4, dots.size)
            dots.forEach { assertNear(dots[0], it) }
            val mixed = marks("$scale-3")
            assertEquals("dash and dot: $mixed", 3, mixed.size)
            assertNear(mixed[0], mixed[2])
            assertTrue("a dash between dots: $mixed", mixed[1] > 2 * mixed[0])
        }
    }

    /** The lengths (px) of the marks along the middle of the swatch [tag]. */
    private fun marks(tag: String): List<Int> {
        val image = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        val row = (0 until image.width).map {
            Color(image.getPixel(it, image.height / 2)).luminance() < 0.5f
        }
        return row.joinToString("") { if (it) "x" else " " }.split(" ")
            .filter { it.isNotEmpty() }.map { it.length }
    }

    private fun assertNear(expected: Int, actual: Int) =
        assertTrue("$actual px, expected $expected px", abs(expected - actual) <= 2)

    private companion object {
        val SCALES = listOf(1f, 2f)
    }
}
