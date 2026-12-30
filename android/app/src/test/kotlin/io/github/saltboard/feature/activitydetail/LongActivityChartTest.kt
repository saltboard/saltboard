// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.chart.ChartLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The time axis and the line of a recording of minutes and of more than a day. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rUS",
    application = android.app.Application::class,
)
class LongActivityChartTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aLongRecordingIsReadInHours() {
        var short = emptyList<ChartLabel>()
        var long = emptyList<ChartLabel>()
        compose.setContent {
            short = timeAxisLabels(239.0)
            long = timeAxisLabels(26 * 60.0)
        }
        compose.waitForIdle()
        assertTrue(short.toString(), Bidi.strip(short.last().text).endsWith("min"))
        assertTrue(long.toString(), Bidi.strip(long.last().text).endsWith("h"))
        // The labels stand at whole hours of an axis that still counts minutes.
        assertTrue(long.toString(), long.all { it.x % 60 == 0.0 && it.x <= 26 * 60 })
    }

    /** Steps that fit a clock: 0, 2, 4, 6 h for seven hours, never 2.5 h. */
    @Test
    fun hoursAreReadInWholeSteps() {
        val lengths = listOf(4.0, 4.2, 5.5, 7.0, 10.0, 13.0, 26.0, 50.0, 100.0, 240.0)
        val labels = mutableMapOf<Double, List<ChartLabel>>()
        compose.setContent { lengths.forEach { labels[it] = timeAxisLabels(it * 60) } }
        compose.waitForIdle()
        lengths.forEach { hours ->
            val axis = labels.getValue(hours)
            assertTrue("$hours: $axis", axis.size in 3..5)
            assertTrue("$hours: $axis", axis.all { it.x % 60 == 0.0 && it.x <= hours * 60 })
        }
        assertEquals(
            listOf("0", "2", "4", "6 h"),
            labels.getValue(7.0).map { Bidi.strip(it.text) },
        )
        assertEquals(
            listOf("0", "12", "24 h"),
            labels.getValue(26.0).map { Bidi.strip(it.text) },
        )
    }

    /** Garmin sends a day with a point every few minutes: that is no pause. */
    @Test
    fun onlyAGapLongerThanTheUsualStepBreaksTheLine() {
        val minutes = ChartSeries(List(120) { it / 2.0 }, List(120) { 1.0 })
        assertEquals(1.5, minutes.gapMinutes, 1e-9)
        val seconds = ChartSeries(List(120) { it / 60.0 }, List(120) { 1.0 })
        assertEquals(1.0, seconds.gapMinutes, 1e-9)
        val day = ChartSeries(List(501) { it * 3.0 }, List(501) { 1.0 })
        assertEquals(9.0, day.gapMinutes, 1e-9)
        assertEquals(1.0, ChartSeries(emptyList(), emptyList()).gapMinutes, 0.0)
    }
}
