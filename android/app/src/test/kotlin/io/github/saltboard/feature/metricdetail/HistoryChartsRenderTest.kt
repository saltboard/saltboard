// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.BodyCompositionMath
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The History charts of #135, #136 and #48 as drawn: the Sleep chart's marks and its legend per
 * range (no label on the chart, TalkBack names every line), the Weight legend and Body water
 * choice, and Body Battery's Daily range · Overnight charge switch. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w400dp-h2000dp-mdpi",
    application = android.app.Application::class,
)
class HistoryChartsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-03")

    private fun string(id: Int, vararg args: Any): String = compose.activity.getString(id, *args)

    /** A year of nights around 7 h with Garmin's sleep need of 7 h 30 min on the shown night. */
    private fun sleepState(range: DetailRange): MetricDetailUiState {
        val days = (0L until 400L).map { today.minusDays(it) }
        return MetricDetailUiState(
            metric = DetailMetric.Sleep,
            date = today,
            today = today,
            range = range,
            history = HistoryData(
                primary = days.associateWith { 6.6 + (it.dayOfMonth % 5) * 0.2 },
                goal = mapOf(today to 7.5),
            ),
            historyLoading = false,
        )
    }

    private fun renderSleep(range: DetailRange, dark: Boolean = false): Color {
        var band = Color.Unspecified
        val state = sleepState(range)
        compose.setContent {
            SaltboardTheme(darkTheme = dark, dynamicColor = false) {
                band = MaterialTheme.colorScheme.surfaceContainerHighest
                val card = SaltboardTheme.topics.neutral.container
                Column(Modifier.width(360.dp).background(card).testTag(CARD)) {
                    val points = MetricDetailMath.series(
                        DetailMetric.Sleep,
                        state.history,
                        state.date,
                        state.range,
                    )
                    HistoryCard(state, points, hasValues = true, onRange = {}, onShowDay = {})
                }
            }
        }
        return band
    }

    @Test
    fun shortRangesDrawTheNeedLineAndNameBothLinesInTheLegend() {
        renderSleep(DetailRange.D30)
        val guide = string(R.string.trends_sleep_7h, "7")
        val need = string(R.string.metric_sleep_need)
        // Each name once: in the legend under the chart, never as a label on the bars.
        compose.onAllNodesWithText(guide).assertCountEquals(1)
        compose.onAllNodesWithText(need).assertCountEquals(1)
        compose.onAllNodesWithText(usualLegend(), substring = true).assertCountEquals(0)
        compose.onNodeWithContentDescription("Dashed line at $guide.", substring = true)
            .assertExists()
        compose.onNodeWithContentDescription(need, substring = true).assertExists()
    }

    @Test
    fun trendRangesDrawTheBandBehindALineInLight() = assertTrendRange(dark = false)

    @Test
    fun trendRangesDrawTheBandBehindALineInDark() = assertTrendRange(dark = true)

    private fun assertTrendRange(dark: Boolean) {
        val band = renderSleep(DetailRange.D90, dark)
        compose.onAllNodesWithText(usualLegend()).assertCountEquals(1)
        compose.onAllNodesWithText(string(R.string.metric_sleep_need)).assertCountEquals(0)
        compose.onNodeWithContentDescription("Usual range", substring = true).assertExists()
        val image = compose.onNodeWithTag(CARD).captureToImage()
        val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
        // On an axis fitted to the nights the ± 20 min band is a wide strip, not a sliver.
        assertTrue(
            "band visible (dark=$dark)",
            pixels.count { it == band.toArgb() } > MIN_BAND_PIXELS,
        )
    }

    @Test
    fun weightShowsBodyWaterAndTheLegend() {
        val days = (0L until 30L).map { today.minusDays(it) }
        val state = MetricDetailUiState(
            metric = DetailMetric.Weight,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = HistoryData(
                primary = days.associateWith { 80.0 },
                bodyFat = days.associateWith { 20.0 },
                bodyWater = days.associateWith { 55.0 },
            ),
            historyLoading = false,
        )
        var chosen by mutableStateOf(CompositionMetric.Weight)
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                WeightHistoryCard(state, chosen, { chosen = it }, {}, {})
            }
        }
        compose.onNodeWithText(string(R.string.composition_legend_weigh_ins)).assertExists()
        // How many readings the numbers count.
        compose.onNodeWithContentDescription("30 weigh-ins").assertExists()
        compose.onNodeWithText(
            string(
                R.string.composition_legend_average,
                Format.integer(BodyCompositionMath.TREND_DAYS),
            ),
        ).assertExists()
        compose.onNodeWithText(string(R.string.composition_body_water)).performClick()
        compose.waitForIdle()
        assertTrue(chosen == CompositionMetric.BodyWater)
        compose.onAllNodesWithContentDescription("55.0%", substring = true).fetchSemanticsNodes()
            .let { assertTrue("body water values", it.isNotEmpty()) }
    }

    @Test
    fun bodyBatteryOffersTheOvernightChargeWhenGarminSendsIt() {
        val days = (0L until 30L).map { today.minusDays(it) }
        val history = HistoryData(
            primary = days.associateWith { 80.0 },
            secondary = days.associateWith { 20.0 },
            charge = days.associateWith { 45.0 },
        )
        val state = MetricDetailUiState(
            metric = DetailMetric.BodyBattery,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = history,
            historyLoading = false,
        )
        var view by mutableStateOf(BodyBatteryView.DailyRange)
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                BodyBatteryHistoryCard(state, view, { view = it }, {}, {})
            }
        }
        val charge = string(R.string.metric_bb_view_charge)
        compose.onNodeWithText(string(R.string.metric_bb_view_range)).assertExists()
        compose.onNodeWithText(charge).performClick()
        compose.waitForIdle()
        assertTrue(view == BodyBatteryView.OvernightCharge)
        compose.onNodeWithContentDescription(
            string(R.string.metric_bb_charge_series),
            substring = true,
        ).assertExists()
    }

    @Test
    fun bodyBatteryHasNoSwitchWithoutAnOvernightCharge() {
        val days = (0L until 30L).map { today.minusDays(it) }
        val state = MetricDetailUiState(
            metric = DetailMetric.BodyBattery,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = HistoryData(
                primary = days.associateWith { 80.0 },
                secondary = days.associateWith { 20.0 },
            ),
            historyLoading = false,
        )
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                // A remembered Overnight charge choice falls back to the daily range.
                BodyBatteryHistoryCard(state, BodyBatteryView.OvernightCharge, {}, {}, {})
            }
        }
        compose.onAllNodesWithText(string(R.string.metric_bb_view_charge)).assertCountEquals(0)
        compose.onAllNodesWithText(string(R.string.metric_bb_view_range)).assertCountEquals(0)
    }

    private fun usualLegend() = string(R.string.metric_legend_sleep_usual, "28", "20")

    private companion object {
        const val CARD = "card"

        /** Far below a ± 20 min band on an axis of a few hours, far above stray pixels. */
        const val MIN_BAND_PIXELS = 2_000
    }
}
