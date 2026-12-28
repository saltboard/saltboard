// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.metric.BodyBatteryLevel
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.talkBackText
import java.io.IOException
import java.time.LocalDate
import org.hamcrest.CoreMatchers.equalTo
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ErrorCollector
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the head of a metric's page draws and says in every state: loading, loaded, empty, failed,
 * offline and partly failed, today and on a past day. Each case names the sentence TalkBack reads
 * and then the texts on the screen. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class MetricHeadStatesTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-GB")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Reports every wrong case of a test, not only the first one. */
    @get:Rule
    val cases = ErrorCollector()

    private val today = LocalDate.parse("2026-12-05")
    private val yesterday = today.minusDays(1)
    private val offline = GarminException.Network(IOException())
    private val refused = GarminException.Http(500, "/x")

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

    private fun MetricDetailUiState.failed(error: GarminException = refused) =
        copy(failedChunks = 1, error = error)

    private fun MetricDetailUiState.labelled(label: String) =
        copy(history = history.copy(labels = mapOf(date to label)))

    @Test
    fun theHeadOfAMeasurement() {
        val heartRate = state(DetailMetric.HeartRate)
        val loaded = state(DetailMetric.HeartRate, usual(50.0) + (today to 58.0))
        head(heartRate.loading(), "Heart rate, loading", "—")
        head(
            loaded,
            "Heart rate, 58 beats per minute, 8, higher than your usual (50)",
            "58",
            "bpm",
            "+8 · higher than your usual (50)",
        )
        head(
            state(DetailMetric.HeartRate, usual(50.0) + (today to 51.0)),
            "Heart rate, 51 beats per minute, About the same as your usual (50)",
            "51",
            "bpm",
            "About the same as your usual (50)",
        )
        head(
            state(DetailMetric.HeartRate, mapOf(today to 58.0)),
            "Heart rate, 58 beats per minute, Building your baseline",
            "58",
            "bpm",
            "Building your baseline",
        )
        head(heartRate, "Heart rate, Not synced yet", "—", "Not synced yet")
        head(
            heartRate.copy(date = yesterday),
            "Heart rate, No reading for this day",
            "—",
            "No reading for this day",
        )
        head(heartRate.failed(), "Heart rate, not loaded", "—", "not loaded")
        head(heartRate.failed(offline), "Heart rate, Offline", "—", "Offline")
        // Days that did not load, or are still loading, never hide a value that is there.
        for (partly in listOf(loaded.failed(), loaded.failed(offline), loaded.loading())) {
            head(
                partly,
                "Heart rate, 58 beats per minute, 8, higher than your usual (50)",
                "58",
                "bpm",
                "+8 · higher than your usual (50)",
            )
        }
    }

    @Test
    fun theHeadOfACounter() {
        val steps = state(DetailMetric.Steps)
        head(steps.loading(), "Steps, loading", "—")
        head(steps, "Steps, 0, Building your baseline", "0", "Building your baseline")
        head(
            steps.copy(date = yesterday),
            "Steps, 0, Building your baseline",
            "0",
            "Building your baseline",
        )
        head(steps.failed(), "Steps, not loaded", "—", "not loaded")
        head(steps.failed(offline), "Steps, Offline", "—", "Offline")
        head(steps.copy(error = refused), "Steps, Not synced yet", "—", "Not synced yet")
        head(
            state(DetailMetric.Steps, usual(8_000.0) + (today to 10_000.0)),
            "Steps, 10,000, 25%, higher than your usual (8,000)",
            "10,000",
            "+25% · higher than your usual (8,000)",
        )
    }

    @Test
    fun theHeadWithAWordOfGarmin() {
        val night = state(DetailMetric.Hrv, mapOf(today to 60.0))
        for ((label, word) in listOf(
            "BALANCED" to "Balanced",
            "unbalanced" to "Unbalanced",
            "LOW" to "Low",
            "POOR" to "Poor",
            "NONE" to "Building baseline",
        )) {
            head(
                night.labelled(label),
                "HRV, 60 milliseconds, $word",
                "60",
                "ms",
                word,
            )
        }
        val empty = state(DetailMetric.Hrv)
        head(
            empty.copy(date = yesterday),
            "HRV, No reading for this night",
            "—",
            "No reading for this night",
        )
        // A word without a value is read after the reason, and drawn only while nothing else is.
        head(
            empty.labelled("BALANCED"),
            "HRV, Not synced yet, Balanced",
            "—",
            "Not synced yet",
        )
        head(
            empty.labelled("BALANCED").loading(),
            "HRV, loading, Balanced",
            "—",
            "Balanced",
        )
        for ((value, word) in listOf(
            25.0 to "Rest",
            26.0 to "Low",
            51.0 to "Medium",
            76.0 to "High",
        )) {
            val shown = value.toInt().toString()
            head(
                state(DetailMetric.Stress, mapOf(today to value)),
                "Stress, $shown, $word",
                shown,
                word,
            )
        }
    }

    @Test
    fun theHeadOfTheSleep() {
        val night = state(DetailMetric.Sleep, mapOf(today to 7.5))
        for ((label, word) in listOf(
            "EXCELLENT" to "Excellent",
            "GOOD" to "Good",
            "fair" to "Fair",
            "POOR" to "Poor",
        )) {
            head(night.labelled(label), "Sleep, 7 hours 30 minutes, $word", "7h 30m", word)
        }
        // Neither Garmin's word nor a usual: the value stands alone.
        head(night, "Sleep, 7 hours 30 minutes", "7h 30m")
        head(
            state(DetailMetric.Sleep, usual(6.5) + (today to 7.5)),
            "Sleep, 7 hours 30 minutes, 1 hour, higher than your usual (6 hours 30 minutes)",
            "7h 30m",
            "+1h 00m · higher than your usual (6h 30m)",
        )
    }

    @Test
    fun theHeadOfTheWeight() {
        val weight = state(DetailMetric.Weight)
        fun weighIn(date: String, grams: Double) = WeightEntry(calendarDate = date, weight = grams)
        head(weight.loading(), "Weight, loading", "—")
        head(
            weight.copy(weighInSearch = WeighInSearchState.Searching),
            "Weight, loading",
            "—",
        )
        for (error in listOf(refused, offline)) {
            head(
                weight.copy(weighInSearch = WeighInSearchState.Failed, error = error),
                "Weight, Couldn't load weigh-ins",
                "—",
                "Couldn't load weigh-ins",
            )
        }
        head(
            weight.copy(weighInSearch = WeighInSearchState.None),
            "Weight, No weigh-ins in the last 5 years",
            "—",
            "No weigh-ins in the last 5 years",
        )
        head(
            weight.copy(weighInSearch = WeighInSearchState.None, date = yesterday),
            "Weight, No reading for this day",
            "—",
            "No reading for this day",
        )
        head(weight.failed(), "Weight, not loaded", "—", "not loaded")
        head(
            weight.copy(
                weighIns = listOf(weighIn("2026-12-02", 80_800.0), weighIn("2026-12-03", 80_400.0)),
            ),
            "Weight, 80.4 kilograms, Last weigh-in 3 December, 0.4 kilograms, " +
                "Lower than on 2 December",
            "80.4",
            "kg",
            "Last weigh-in 3 Dec",
            "−0.4 kg · Lower than on 2 Dec",
        )
    }

    @Test
    fun theHeadOfTheBodyBattery() {
        val battery = state(DetailMetric.BodyBattery)
        head(battery.loading(), "Body Battery, loading", "—")
        head(battery, "Body Battery, Not synced yet", "—", "Not synced yet")
        head(battery.failed(), "Body Battery, not loaded", "—", "not loaded")
        head(battery.failed(offline), "Body Battery, Offline", "—", "Offline")
        head(
            battery.copy(date = yesterday),
            "Body Battery, No reading for this day",
            "—",
            "No reading for this day",
        )
        // A level without the day's range: neither end stands alone.
        head(
            battery.copy(batteryNow = BatteryNow(today, BodyBatteryLevel(55, null), null, 30)),
            "Body Battery, 55",
            "55",
        )
        head(
            battery.copy(
                date = yesterday,
                history = HistoryData(
                    primary = mapOf(yesterday to 80.0),
                    secondary = mapOf(yesterday to 31.0),
                ),
            ),
            "Body Battery, 80, highest 80, lowest 31, Building your baseline",
            "80",
            "high 80 · low 31",
            "Building your baseline",
        )
    }

    @Test
    fun theHeadOfAFitnessEstimate() {
        val none = "No VO2max estimate yet. Garmin estimates it after outdoor runs or walks with " +
            "heart rate."
        val vo2 = state(DetailMetric.Vo2Max)
        head(vo2.loading(), "VO2max, loading", "—")
        head(vo2, "VO2max, $none", none)
        // Unlike the daily metrics, no connection reads as any other failure.
        head(vo2.failed(), "VO2max, not loaded", "—", "not loaded")
        head(vo2.failed(offline), "VO2max, not loaded", "—", "not loaded")
        val estimates = HistoryData(
            primary = mapOf(today.minusDays(9) to 42.2, today.minusDays(40) to 41.1),
            display = mapOf(today.minusDays(9) to 42.0, today.minusDays(40) to 41.0),
        )
        head(
            vo2.copy(history = estimates).failed(),
            "VO2max, 42 millilitres per kilogram per minute, Changed from 41 to 42 on " +
                "26 November, Running estimate · last updated Thu, 26 Nov",
            "42",
            "ml/kg/min",
            "Changed from 41 to 42 on 26 Nov",
            "Running estimate · last updated Thu, 26 Nov",
        )
        val age = state(DetailMetric.FitnessAge)
        val noAge = "No fitness age from Garmin for this range."
        head(age.loading(), "Fitness age, loading", "—")
        head(age, "Fitness age, $noAge", noAge)
        head(age.failed(), "Fitness age, not loaded", "—", "not loaded")
        val samples = mapOf(today to 33.4, today.minusDays(21) to 35.1)
        for ((garmin, line) in listOf(
            FitnessAge(chronologicalAge = 40, achievableFitnessAge = 31.5) to
                "Actual age 40 · achievable 31.5 · Garmin's estimate",
            FitnessAge(chronologicalAge = 40) to "Actual age 40 · Garmin's estimate",
            FitnessAge(chronologicalAge = 0, achievableFitnessAge = 31.5) to "Garmin's estimate",
        )) {
            head(
                state(DetailMetric.FitnessAge, samples).copy(fitnessAges = mapOf(today to garmin)),
                "Fitness age, 33.4 years, 1.7 lower in 30 days, $line",
                "33.4",
                "years",
                "1.7 in 30 days",
                line,
            )
        }
    }

    private var shown by mutableStateOf<MetricDetailUiState?>(null)

    /** Checks what TalkBack reads for the head of [state] and which texts it draws, in order. */
    private fun head(state: MetricDetailUiState, spoken: String, vararg drawn: String) {
        if (shown == null) {
            compose.setContent {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    shown?.let { HeroRow(it) {} }
                }
            }
        }
        shown = state
        compose.waitForIdle()
        val node = compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion),
            useUnmergedTree = true,
        ).fetchSemanticsNode()
        cases.checkThat(node.talkBackText(), equalTo(spoken))
        // A blank text is the placeholder of a line.
        cases.checkThat(spoken, node.texts().filter { it.isNotBlank() }, equalTo(drawn.toList()))
    }

    private fun SemanticsNode.texts(): List<String> =
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            children.flatMap { it.texts() }
}
