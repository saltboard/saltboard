// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.testing.LocaleRule
import java.time.LocalDate
import org.hamcrest.CoreMatchers.equalTo
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ErrorCollector
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the History card of each kind of page shows in every state: loading, loaded, empty, failed
 * and partly failed. Each case names what TalkBack reads, in order, without the range buttons,
 * which are the same everywhere. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class HistoryCardStatesTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-GB")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Reports every wrong case of a test, not only the first one. */
    @get:Rule
    val cases = ErrorCollector()

    private val today = LocalDate.parse("2026-12-05")
    private val yesterday = today.minusDays(1)

    /** 28 days of [value] before today, enough for a usual. */
    private fun usual(value: Double) = (1L..28L).associate { today.minusDays(it) to value }

    private fun state(metric: DetailMetric, values: Map<LocalDate, Double> = emptyMap()) =
        MetricDetailUiState(
            metric = metric,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = HistoryData(primary = values),
            historyLoading = false,
            // The weight says why it has no average line once its days were read.
            readBlocks = if (metric == DetailMetric.Weight) {
                MetricDetailMath.chunks(
                    DateRange.lastDays(today, 60),
                    metric.source.chunkDays,
                    today,
                ).map { it.start }.toSet()
            } else {
                emptySet()
            },
        )

    private val running = mapOf(today.minusDays(9) to 42.2, today.minusDays(20) to 41.1)
    private val cycling = mapOf(today.minusDays(3) to 45.5)

    private fun MetricDetailUiState.loading() = copy(historyLoading = true)

    private fun MetricDetailUiState.failed() = copy(failedChunks = 1)

    @Test
    fun aDailyMetricWithoutValues() {
        val heartRate = state(DetailMetric.HeartRate)
        history(
            heartRate.loading(),
            "History, 6 Nov – 5 Dec",
        )
        history(
            heartRate,
            "History, 6 Nov – 5 Dec",
            "No Heart rate readings in these 30 days",
            "Pick a longer range to look further back.",
            "Minimum, —",
            "Average, —",
            "Maximum, —",
        )
        history(
            heartRate.copy(range = DetailRange.Y1),
            "History, Dec 2025 – Dec 2026",
            "Nothing in the last year",
            "Minimum, —",
            "Average, —",
            "Maximum, —",
        )
        history(
            heartRate.failed(),
            "History, 6 Nov – 5 Dec",
            "not loaded",
            "Minimum, —",
            "Average, —",
            "Maximum, —",
        )
    }

    @Test
    fun theUsualOfTheHeartRate() {
        history(
            state(DetailMetric.HeartRate, mapOf(today to 58.0, yesterday to 52.0)),
            "History, 6 Nov – 5 Dec",
            "Heart rate, 2 points. Average 55 beats per minute, lowest 52 beats per minute, " +
                "highest 58 beats per minute.",
            "Building your baseline",
            "Minimum, 52 beats per minute",
            "Average, 55 beats per minute",
            "Maximum, 58 beats per minute",
        )
        history(
            state(DetailMetric.HeartRate, usual(50.0) + (today to 58.0)),
            "History, 6 Nov – 5 Dec",
            "Heart rate, 29 points. Average 50 beats per minute, lowest 50 beats per minute, " +
                "highest 58 beats per minute. Usual range 47 to 53 beats per minute.",
            "The shaded band is your usual resting heart rate " +
                "(28-day average ± 3 beats per minute).",
            "Minimum, 50 beats per minute",
            "Average, 50 beats per minute",
            "Maximum, 58 beats per minute",
        )
        history(
            state(DetailMetric.HeartRate, usual(50.0) + (today to 58.0)).failed(),
            "History, 6 Nov – 5 Dec",
            "Heart rate, 29 points. Average 50 beats per minute, lowest 50 beats per minute, " +
                "highest 58 beats per minute. Usual range 47 to 53 beats per minute.",
            "The shaded band is your usual resting heart rate " +
                "(28-day average ± 3 beats per minute).",
            "Minimum, 50 beats per minute",
            "Average, 50 beats per minute",
            "Maximum, 58 beats per minute",
        )
    }

    @Test
    fun theLegendsOfADailyMetric() {
        history(
            state(DetailMetric.Hrv, mapOf(today to 60.0, yesterday to 50.0)),
            "History, 6 Nov – 5 Dec",
            "HRV, 2 points. Average 55 milliseconds, lowest 50 milliseconds, highest 60 " +
                "milliseconds.",
            "The shaded band is your balanced range from Garmin. The dashed line is the 7-day " +
                "average.",
            "Minimum, 50 milliseconds",
            "Average, 55 milliseconds",
            "Maximum, 60 milliseconds",
        )
        history(
            state(DetailMetric.Spo2, mapOf(today to 96.0, yesterday to 95.0)),
            "History, 6 Nov – 5 Dec",
            "Blood oxygen (SpO2), 2 points. Average 96 percent, lowest 95 percent, highest 96 " +
                "percent.",
            "The solid line is the daily average, the dashed line the lowest reading.",
            "Minimum, 95 percent",
            "Average, 96 percent",
            "Maximum, 96 percent",
        )
        history(
            state(DetailMetric.Steps, mapOf(today to 9_000.0, yesterday to 7_000.0)),
            "History, 6 Nov – 5 Dec",
            "Steps, 2 points. Average 8,000, lowest 7,000, highest 9,000.",
            "Minimum, 7,000",
            "Average, 8,000",
            "Maximum, 9,000",
        )
    }

    @Test
    fun theViewsOfTheBodyBattery() {
        val days = usual(80.0).keys
        val charged = state(DetailMetric.BodyBattery).copy(
            history = HistoryData(
                primary = days.associateWith { 80.0 },
                secondary = days.associateWith { 20.0 },
                charge = days.associateWith { 45.0 },
            ),
        )
        history(
            state(DetailMetric.BodyBattery),
            "History, 6 Nov – 5 Dec",
            "No Body Battery readings in these 30 days",
            "Pick a longer range to look further back.",
            "Minimum, —",
            "Average, —",
            "Maximum, —",
        )
        history(
            charged,
            "History, 6 Nov – 5 Dec",
            "Daily range",
            "Overnight charge",
            "Body Battery, 28 points. Average 80, lowest 80, highest 80.",
            "Minimum, 80",
            "Average, 80",
            "Maximum, 80",
        )
        battery = BodyBatteryView.OvernightCharge
        history(
            charged,
            "History, 6 Nov – 5 Dec",
            "Daily range",
            "Overnight charge",
            "Body Battery overnight charge, 28 points. Average 45, lowest 45, highest 45.",
            "Minimum, 45",
            "Average, 45",
            "Maximum, 45",
        )
        // A choice from another day stays without effect where no night has a charge.
        history(
            charged.copy(history = charged.history.copy(charge = emptyMap())),
            "History, 6 Nov – 5 Dec",
            "Body Battery, 28 points. Average 80, lowest 80, highest 80.",
            "Minimum, 80",
            "Average, 80",
            "Maximum, 80",
        )
    }

    @Test
    fun theWeightWithoutWeighIns() {
        val weight = state(DetailMetric.Weight)
        history(
            weight.loading(),
            "History, 6 Nov – 5 Dec",
        )
        history(
            weight,
            "History, 6 Nov – 5 Dec",
            "No Weight readings in these 30 days",
            "Pick a longer range to look further back.",
            "Minimum, —",
            "Average, —",
            "Maximum, —",
        )
        history(
            weight.copy(range = DetailRange.Y1),
            "History, Dec 2025 – Dec 2026",
            "Nothing in the last year",
            "Minimum, —",
            "Average, —",
            "Maximum, —",
        )
        history(
            weight.failed(),
            "History, 6 Nov – 5 Dec",
            "not loaded",
            "Minimum, —",
            "Average, —",
            "Maximum, —",
        )
    }

    @Test
    fun oneWeighIn() {
        val one = state(DetailMetric.Weight, mapOf(yesterday to 80.4))
        history(
            one,
            "History, 6 Nov – 5 Dec",
            "Weight, 1 point. Average 80.4 kilograms, lowest 80.4 kilograms, highest 80.4 " +
                "kilograms.",
            "Weigh-ins",
            "Too few readings close together in this range for a 14-day average line.",
            "Minimum, 80.4 kilograms",
            "Average, 80.4 kilograms",
            "Maximum, 80.4 kilograms",
            "1 weigh-in",
        )
        // Of days that did not load nobody knows how many weigh-ins they have.
        history(
            one.failed(),
            "History, 6 Nov – 5 Dec",
            "Weight, 1 point. Average 80.4 kilograms, lowest 80.4 kilograms, highest 80.4 " +
                "kilograms.",
            "Weigh-ins",
            "Minimum, 80.4 kilograms",
            "Average, 80.4 kilograms",
            "Maximum, 80.4 kilograms",
        )
    }

    @Test
    fun theSwitchOfTheWeight() {
        val dense = state(DetailMetric.Weight).copy(
            history = HistoryData(
                primary = usual(80.0),
                bodyFat = mapOf(yesterday to 25.1, today.minusDays(60) to 26.0),
            ),
        )
        history(
            dense,
            "History, 6 Nov – 5 Dec",
            "Weight",
            "Body fat",
            "Weight, 28 points. Average 80.0 kilograms, lowest 80.0 kilograms, highest 80.0 " +
                "kilograms. Latest 14-day average: 80.0 kilograms.",
            "Weigh-ins",
            "14-day average",
            "Minimum, 80.0 kilograms",
            "Average, 80.0 kilograms",
            "Maximum, 80.0 kilograms",
            "28 weigh-ins",
        )
        composition = CompositionMetric.BodyFat
        history(
            dense,
            "History, 6 Nov – 5 Dec",
            "Weight",
            "Body fat",
            "Body fat, 1 point. Average 25.1%, lowest 25.1%, highest 25.1%.",
            "Weigh-ins",
            "Too few readings close together in this range for a 14-day average line.",
            "Minimum, 25.1%",
            "Average, 25.1%",
            "Maximum, 25.1%",
            "1 weigh-in",
        )
        val older = dense.history.copy(bodyFat = mapOf(today.minusDays(60) to 26.0))
        history(
            dense.copy(history = older),
            "History, 6 Nov – 5 Dec",
            "Weight",
            "Body fat",
            "No Body fat readings in these 30 days",
            "Body fat, muscle and body water come from a Garmin Index scale. Manual entries " +
                "have weight only.",
            "Minimum, —",
            "Average, —",
            "Maximum, —",
        )
    }

    /** A scale that measures the weight alone has no switch, whatever another day chose. */
    @Test
    fun theWeightAloneHasNoSwitch() {
        composition = CompositionMetric.BodyFat
        history(
            state(DetailMetric.Weight, mapOf(yesterday to 80.4)),
            "History, 6 Nov – 5 Dec",
            "Weight, 1 point. Average 80.4 kilograms, lowest 80.4 kilograms, highest 80.4 " +
                "kilograms.",
            "Weigh-ins",
            "Too few readings close together in this range for a 14-day average line.",
            "Minimum, 80.4 kilograms",
            "Average, 80.4 kilograms",
            "Maximum, 80.4 kilograms",
            "1 weigh-in",
        )
    }

    @Test
    fun theVo2MaxWithoutEstimates() {
        val vo2 = state(DetailMetric.Vo2Max)
        history(
            vo2.loading(),
            "History, running · 6 Nov – 5 Dec",
        )
        history(
            vo2,
            "History, running · 6 Nov – 5 Dec",
            "No data for this range",
        )
        history(
            vo2.failed(),
            "History, running · 6 Nov – 5 Dec",
            "not loaded",
        )
        history(
            vo2.copy(range = DetailRange.All),
            "History, running · Dec 2023 – Dec 2026",
            "No data for this range",
            "Show earlier",
        )
    }

    @Test
    fun theEstimatesOfTheVo2Max() {
        val vo2 = state(DetailMetric.Vo2Max)
        history(
            vo2.copy(history = HistoryData(running)),
            "History, running · 6 Nov – 5 Dec",
            "VO2max over 30 days: 2 estimates, from 41.1 to 42.2, latest 42.2 on 26 November.",
            "Dots = days Garmin updated the estimate. Dashed = no new estimate since.",
            "Lowest, 41.1",
            "Highest, 42.2",
            "Updates, 2",
        )
        history(
            vo2.copy(history = HistoryData(running), range = DetailRange.D90),
            "History, running · 7 Sept – 5 Dec",
            "VO2max over 90 days: 2 estimates, from 41.1 to 42.2, latest 42.2 on 26 November. " +
                "Usual range 40.7 to 42.7 millilitres per kilogram per minute.",
            "Dots = days Garmin updated the estimate. Dashed = no new estimate since.",
            "The shaded band is your usual VO2max (average of this range ± 1).",
            "Lowest, 41.1",
            "Highest, 42.2",
            "Updates, 2",
        )
        // Nothing in the range: the older value is carried across it.
        history(
            vo2.copy(history = HistoryData(mapOf(today.minusDays(50) to 40.0))),
            "History, running · 6 Nov – 5 Dec",
            "Dots = days Garmin updated the estimate. Dashed = no new estimate since.",
            "No new estimate in this range",
        )
    }

    @Test
    fun theSwitchOfTheVo2Max() {
        val both = state(DetailMetric.Vo2Max).copy(history = HistoryData(running, cycling))
        history(
            both,
            "History, running · 6 Nov – 5 Dec",
            "Running",
            "Cycling",
            "VO2max over 30 days: 2 estimates, from 41.1 to 42.2, latest 42.2 on 26 November.",
            "Dots = days Garmin updated the estimate. Dashed = no new estimate since.",
            "Lowest, 41.1",
            "Highest, 42.2",
            "Updates, 2",
        )
        history(
            both.copy(vo2Choice = Vo2Sport.Cycling),
            "History, cycling · 6 Nov – 5 Dec",
            "Running",
            "Cycling",
            "VO2max over 30 days: 1 estimate, from 45.5 to 45.5, latest 45.5 on 2 December.",
            "Dots = days Garmin updated the estimate. Dashed = no new estimate since.",
            "Lowest, 45.5",
            "Highest, 45.5",
            "Updates, 1",
        )
    }

    @Test
    fun allYearsOfTheVo2Max() {
        val years = (0L..35L).map { LocalDate.parse("2024-01-10").plusMonths(it) }
            .filterNot { it.isAfter(today) }
            .associateWith { 40.0 + 1.5 * (it.year - 2024) }
        val usual = DateRange(Vo2Blocks.usualStart(today), today)
        val all = state(DetailMetric.Vo2Max).copy(
            history = HistoryData(years),
            range = DetailRange.All,
            readBlocks = MetricDetailMath.chunks(usual, 28, today).map { it.start }.toSet(),
        )
        history(
            all,
            "History, running · Dec 2023 – Dec 2026",
            "VO2max, Dec 2023 – Dec 2026: 35 estimates, from 40.0 to 43.0, latest 43.0 on 10 " +
                "November 2026.",
            "Estimates",
            "Typical value per year",
            "Typical value per year, 2024: 40.0, 2025: 41.5, 2026: 43.0",
            "Lowest, 40.0",
            "Highest, 43.0",
            "Updates, 35",
            "Show earlier",
        )
        // No median stands for a year that was not read.
        history(
            all.copy(readBlocks = emptySet()),
            "History, running · Dec 2023 – Dec 2026",
            "VO2max, Dec 2023 – Dec 2026: 35 estimates, from 40.0 to 43.0, latest 43.0 on 10 " +
                "November 2026.",
            "Estimates",
            "Lowest, 40.0",
            "Highest, 43.0",
            "Updates, 35",
            "Show earlier",
        )
    }

    @Test
    fun theHistoryOfTheFitnessAge() {
        val age = state(DetailMetric.FitnessAge)
        val samples = mapOf(today to 33.4, today.minusDays(21) to 35.1)
        history(
            age.loading(),
            "History, weekly · Nov – Dec",
        )
        history(
            age,
            "History, weekly · Nov – Dec",
            "No data for this range",
        )
        history(
            age.failed(),
            "History, weekly · Nov – Dec",
            "not loaded",
        )
        history(
            state(DetailMetric.FitnessAge, samples),
            "History, weekly · Nov – Dec",
            "Fitness age over 30 days: 2 weekly samples, from 33.4 to 35.1 years.",
        )
        val garmin = FitnessAge(chronologicalAge = 40, achievableFitnessAge = 31.5)
        history(
            state(DetailMetric.FitnessAge, samples).copy(
                fitnessAges = mapOf(today to garmin),
                range = DetailRange.Y1,
            ),
            "History, weekly · Dec 2025 – Dec 2026",
            "Fitness age over a year: 2 weekly samples, from 33.4 to 35.1 years.",
        )
    }

    private var composition by mutableStateOf(CompositionMetric.Weight)
    private var battery by mutableStateOf(BodyBatteryView.DailyRange)
    private var shown by mutableStateOf<MetricDetailUiState?>(null)

    /** Checks what the History card of [state] says, in order. */
    private fun history(state: MetricDetailUiState, vararg said: String) {
        if (shown == null) {
            compose.setContent {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Box(Modifier.testTag(CARD)) { shown?.let { HistoryOf(it) } }
                }
            }
        }
        shown = state
        compose.waitForIdle()
        val card = compose.onNodeWithTag(CARD, useUnmergedTree = true).fetchSemanticsNode()
        cases.checkThat(card.said(), equalTo(said.toList()))
    }

    /** The card as the page of the metric draws it. */
    @Composable
    private fun HistoryOf(state: MetricDetailUiState) = when (state.metric) {
        DetailMetric.Vo2Max, DetailMetric.FitnessAge ->
            FitnessHistoryCard(state, {}, {}, {}, {})

        DetailMetric.Weight -> WeightHistoryCard(state, composition, {}, {}, {})

        DetailMetric.BodyBattery -> BodyBatteryHistoryCard(state, battery, {}, {}, {})

        else -> {
            val points =
                MetricDetailMath.series(state.metric, state.history, state.date, state.range)
            HistoryCard(state, points, points.any { it.value != null }, {}, {})
        }
    }

    private fun SemanticsNode.said(): List<String> {
        val description = config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
        val text = config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        val own = (description ?: text).takeUnless { it in RANGE_BUTTONS }
        val under = if (config.isClearingSemantics) emptyList() else children.flatMap { it.said() }
        return listOfNotNull(own) + under
    }

    private companion object {
        const val CARD = "card"
        val RANGE_BUTTONS = setOf(
            "Last 7 days",
            "Last 30 days",
            "Last 90 days",
            "Last year, weekly averages",
            "All, Last 3 years, weekly",
        )
    }
}
