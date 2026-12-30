// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.testing.InWindow
import io.github.saltboard.testing.WindowSize
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The bpm axis of the heart rate card at 200 % font: a label at each round step, five at most, and
 * none touches the next.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h1600dp-xhdpi",
    application = android.app.Application::class,
)
class HeartRateAxisTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun day(min: Int, max: Int) = HeartRateModel(
        hours = listOf(0.0, 6.0, 12.0),
        bpm = listOf(min + 5.0, max - 5.0, min + 10.0),
        min = min,
        max = max,
        resting = null,
    )

    @Test
    fun theLabelsStandApartAtTheLargestFont() {
        // 50, 100, 150, 200 and 40, 80, 120, 160, 200.
        val labels = mapOf(day(50, 171) to 4, day(41, 190) to 5)
        compose.setContent {
            InWindow(WindowSize(411, 2f)) {
                Column { labels.keys.forEach { HeartRateCard(it, isToday = false, onOpen = {}) } }
            }
        }
        labels.forEach { (day, count) -> assertEquals("${day.min}..${day.max}", count, shown(day)) }
    }

    /** The labels right of the plot of [day]'s chart: the runs of rows with ink. */
    private fun shown(day: HeartRateModel): Int {
        val spoken = compose.activity.getString(
            R.string.today_hr_a11y,
            Format.integer(day.min),
            Format.integer(day.max),
        )
        val image = compose
            .onNode(hasContentDescription(spoken, substring = true), useUnmergedTree = true)
            .captureToImage()
        val pixels = image.toPixelMap()
        val card = pixels[image.width - 1, 0]
        val axis = with(compose.density) { image.width - AXIS_WIDTH.roundToPx() }
        val ink = (0 until image.height).map { y ->
            (axis until image.width).any { x -> abs(pixels[x, y].green - card.green) > INK }
        }
        return ink.zipWithNext().count { (above, below) -> !above && below } +
            if (ink.first()) 1 else 0
    }

    private companion object {
        /** Part of the width of a three-digit label, so nothing of the plot is in it. */
        val AXIS_WIDTH = 30.dp

        const val INK = 0.2f
    }
}
