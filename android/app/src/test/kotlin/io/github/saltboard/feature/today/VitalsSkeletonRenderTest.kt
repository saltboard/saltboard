// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The loading vitals tiles read as lines of text: the pills under each other have space between
 * them and rounded ends. That the row keeps the loaded row's height is `VitalsRowRenderTest`'s job.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-w360dp-h800dp-mdpi",
)
class VitalsSkeletonRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun thePillsOfATileDoNotTouchAndHaveRoundedEnds() {
        var block = Color.Unspecified
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                block = MaterialTheme.colorScheme.surfaceContainerHighest
                Box(Modifier.width(ROW_DP.dp).testTag(ROW)) { VitalsSkeleton() }
            }
        }
        val pixels = compose.onNodeWithTag(ROW).captureToImage().toPixelMap()
        fun isBlock(x: Int, y: Int) = pixels[x, y].toArgb() == block.toArgb()
        // The first tile: its pills start at the card's 8 dp padding.
        val pills = runs(pixels.height) { y -> isBlock(PILL_X, y) }
        // Badge, label, number and one status line.
        assertEquals("pills in the first tile: $pills", 4, pills.size)
        pills.zipWithNext().drop(1).forEach { (above, below) ->
            assertTrue("$above and $below touch", below.first - above.last > 4)
        }
        pills.drop(1).forEach { pill ->
            assertTrue("$pill has square ends", !isBlock(PAD, pill.first))
        }
    }

    /** The stretches of 0 until [size] where [inside] holds. */
    private fun runs(size: Int, inside: (Int) -> Boolean): List<IntRange> {
        val found = mutableListOf<IntRange>()
        var start = -1
        for (i in 0..size) {
            val on = i < size && inside(i)
            if (on && start < 0) start = i
            if (!on && start >= 0) {
                found += start until i
                start = -1
            }
        }
        return found
    }

    private companion object {
        const val ROW = "row"
        const val ROW_DP = 328

        /** A shared tile's padding: where its pills start. */
        const val PAD = 8

        /** A column through every pill, past their rounded ends. */
        const val PILL_X = 26
    }
}
