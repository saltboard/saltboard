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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
        )

    private fun MetricDetailUiState.loading() = copy(historyLoading = true)

    private fun MetricDetailUiState.failed() = copy(failedChunks = 1)

    @Test
    fun theHistoryOfADailyMetric() {
        val heartRate = state(DetailMetric.HeartRate)
        history(heartRate.loading())
        history(heartRate)
        history(heartRate.copy(range = DetailRange.Y1))
        history(heartRate.failed())
        history(state(DetailMetric.HeartRate, mapOf(today to 58.0, yesterday to 52.0)))
        history(state(DetailMetric.HeartRate, usual(50.0) + (today to 58.0)))
        history(state(DetailMetric.HeartRate, usual(50.0) + (today to 58.0)).failed())
        history(state(DetailMetric.Hrv, mapOf(today to 60.0, yesterday to 50.0)))
        history(state(DetailMetric.Spo2, mapOf(today to 96.0, yesterday to 95.0)))
        history(state(DetailMetric.Steps, mapOf(today to 9_000.0, yesterday to 7_000.0)))
    }

    @Test
    fun theHistoryOfTheBodyBattery() {
        val days = usual(80.0).keys
        val charged = state(DetailMetric.BodyBattery).copy(
            history = HistoryData(
                primary = days.associateWith { 80.0 },
                secondary = days.associateWith { 20.0 },
                charge = days.associateWith { 45.0 },
            ),
        )
        history(state(DetailMetric.BodyBattery))
        history(charged)
        battery = BodyBatteryView.OvernightCharge
        history(charged)
        // A choice from another day stays without effect where no night has a charge.
        history(charged.copy(history = charged.history.copy(charge = emptyMap())))
    }

    @Test
    fun theHistoryOfTheWeight() {
        val weight = state(DetailMetric.Weight)
        val dense = weight.copy(
            history = HistoryData(
                primary = usual(80.0),
                bodyFat = mapOf(yesterday to 25.1, today.minusDays(60) to 26.0),
            ),
        )
        history(weight.loading())
        history(weight)
        history(weight.copy(range = DetailRange.Y1))
        history(weight.failed())
        history(state(DetailMetric.Weight, mapOf(yesterday to 80.4)))
        history(state(DetailMetric.Weight, mapOf(yesterday to 80.4)).failed())
        history(dense)
        composition = CompositionMetric.BodyFat
        history(dense)
        val older = dense.history.copy(bodyFat = mapOf(today.minusDays(60) to 26.0))
        history(dense.copy(history = older))
        history(state(DetailMetric.Weight, mapOf(yesterday to 80.4)))
    }

    @Test
    fun theHistoryOfTheVo2Max() {
        val vo2 = state(DetailMetric.Vo2Max)
        val running = mapOf(today.minusDays(9) to 42.2, today.minusDays(20) to 41.1)
        val cycling = mapOf(today.minusDays(3) to 45.5)
        history(vo2.loading())
        history(vo2)
        history(vo2.failed())
        history(vo2.copy(range = DetailRange.All))
        history(vo2.copy(history = HistoryData(running)))
        history(vo2.copy(history = HistoryData(running), range = DetailRange.D90))
        // Nothing in the range: the older value is carried across it.
        history(vo2.copy(history = HistoryData(mapOf(today.minusDays(50) to 40.0))))
        history(vo2.copy(history = HistoryData(running, cycling)))
        history(
            vo2.copy(history = HistoryData(running, cycling), vo2Choice = Vo2Sport.Cycling),
        )
        val years = (0L..35L).map { LocalDate.parse("2024-01-10").plusMonths(it) }
            .filterNot { it.isAfter(today) }
            .associateWith { 40.0 + 1.5 * (it.year - 2024) }
        val usual = DateRange(Vo2Blocks.usualStart(today), today)
        val all = vo2.copy(
            history = HistoryData(years),
            range = DetailRange.All,
            readBlocks = MetricDetailMath.chunks(usual, 28, today).map { it.start }.toSet(),
        )
        history(all)
        history(all.copy(readBlocks = emptySet()))
    }

    @Test
    fun theHistoryOfTheFitnessAge() {
        val age = state(DetailMetric.FitnessAge)
        val samples = mapOf(today to 33.4, today.minusDays(21) to 35.1)
        history(age.loading())
        history(age)
        history(age.failed())
        history(state(DetailMetric.FitnessAge, samples))
        val garmin = FitnessAge(chronologicalAge = 40, achievableFitnessAge = 31.5)
        history(
            state(DetailMetric.FitnessAge, samples).copy(
                fitnessAges = mapOf(today to garmin),
                range = DetailRange.Y1,
            ),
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
        val own = description ?: config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        val under = if (config.isClearingSemantics) emptyList() else children.flatMap { it.said() }
        return listOfNotNull(own) + under
    }

    private companion object {
        const val CARD = "card"
    }
}
