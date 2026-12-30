// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.talkBackText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads on the header of an activity's chart: only the title while the chart under it
 * says its numbers, all of them in words while it is folded away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h914dp-mdpi",
    application = android.app.Application::class,
)
class ChartHeaderTalkBackTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-US")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theNumbersAreReadOnce() {
        val chart = ActivityChart(
            ChartMetric.HeartRate,
            ChartSeries(listOf(0.0, 1.0), listOf(120.0, 140.0)),
            min = 120.0,
            avg = 130.0,
            max = 140.0,
            expanded = true,
            yTicks = listOf(100.0, 120.0, 140.0),
        )
        val charts = ActivityChartsUi(ChartXAxis.Distance, xMax = 1.0, charts = listOf(chart))
        compose.setContent {
            MaterialTheme { ActivityChartsSection(charts, Color.Blue, waterHrNote = false) }
        }
        val numbers = "Average 130 beats per minute, lowest 120 beats per minute, " +
            "highest 140 beats per minute."

        assertEquals("Heart rate", header().fetchSemanticsNode().talkBackText())
        header().performClick()
        compose.waitForIdle()
        val folded = header().fetchSemanticsNode().talkBackText()
        assertEquals("Heart rate over distance. $numbers", folded)
    }

    /** The one node that says whether the chart is open. */
    private fun header() = compose.onNode(
        SemanticsMatcher("a header that folds") { node ->
            SemanticsProperties.StateDescription in node.config &&
                SemanticsProperties.Role in node.config
        },
        useUnmergedTree = true,
    )
}
