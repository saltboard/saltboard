// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.components.WeightModel
import io.github.saltboard.core.ui.components.WeightRow
import io.github.saltboard.core.ui.theme.topic
import io.github.saltboard.feature.today.TodayFitTest
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.shippedLanguages
import java.time.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The cards of Me and the list of all metrics show every text whole ([TodayFitTest]). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class MeCardsFitTest(language: String) : TodayFitTest(language) {
    private val today = MeSamples.today
    private val open: (DetailMetric, DetailRange) -> Unit = { _, _ -> }
    private val restingHr = MeSamples.average(108.0, 112.0, 105.0)
    private val sleep = MeSamples.average(37_620.0)

    @Test
    fun theStrongCardAndTheRowsAreWhole() = assertWhole(
        mapOf(
            "years" to { Vo2Card(MeSamples.sixYears, today, open) },
            "stale ride" to { Vo2Card(MeSamples.stale, today, open) },
            "steps" to { StepsHeroCard(MeSamples.average(23_456.0), open) },
            "learning" to { LearningCard(MeSamples.learning) },
            "weight" to { WeightRow(weight(today), today, onOpen = {}) },
            "earlier sports" to { PastSportsRows(MeSamples.pastSports, onOpen = {}) },
            "changes" to { MeChangesCard(MeSamples.changes, open) },
            "reference" to { BelowReferenceCard(MeSamples.belowReference, open) },
            "old weight" to { WeightRow(weight(LocalDate.of(2025, 9, 28)), today, onOpen = {}) },
        ),
    )

    /** The usual strong card is as high as what stands for it while it loads. */
    @Test
    fun theStrongCardKeepsItsHeight() = assertWhole(
        cards = mapOf("usual" to { Vo2Card(MeSamples.threeYears, today, open) }),
        skeletons = mapOf(
            "usual" to {
                CompositionLocalProvider(LocalAppClock provides FakeClock(today)) { HeroSkeleton() }
            },
        ),
    )

    /**
     * The card holds the texts of every metric, in the room of the longest, and all four choices.
     */
    @Test
    fun theOwnMonthsAreWhole() = assertWhole(
        mapOf(
            "highest" to { OwnMonthsCard(MeSamples.monthsEndingWith(99_803.0)) },
            "among" to { OwnMonthsCard(MeSamples.months) },
            "lowest" to { OwnMonthsCard(MeSamples.monthsEndingWith(1.0)) },
        ),
    )

    private fun weight(day: LocalDate) =
        WeightModel(112.4, bodyFatPercent = 22.4, date = day, outOfDate = day != today)

    @Test
    fun theTilesAreWhole() {
        val age = FitnessAgeTile(age = 48.8, actualAge = 41, achievable = 38.8)
        assertWhole(
            mapOf(
                "age and heart" to { Tiles(age, sleep = null) },
                "an earlier age" to { Tiles(age.copy(from = LocalDate.of(2026, 11, 28)), null) },
                "heart and sleep" to { Tiles(age = null, sleep) },
            ),
        )
        assertSideBySide("age and heart", "an earlier age", "heart and sleep")
    }

    @Composable
    private fun Tiles(age: FitnessAgeTile?, sleep: DailyAverage?) {
        fun <T : Any> section(value: T?) = value?.let { Section.Shown(it) } ?: Section.Hidden
        val model = MeModel(
            fitnessAge = section(age),
            restingHr = Section.Shown(restingHr),
            sleep = section(sleep),
        )
        LazyColumn(Modifier.heightIn(max = 2_000.dp)) {
            tiles(model, MeActions(open, allMetrics = {}, openSport = {}, refresh = {}))
        }
    }

    @Test
    fun theListOfAllMetricsIsWhole() {
        val values = mapOf(
            DetailMetric.HeartRate to 108.0,
            DetailMetric.Hrv to 128.0,
            DetailMetric.BodyBattery to 100.0,
            DetailMetric.Stress to 88.0,
            DetailMetric.Spo2 to 100.0,
            DetailMetric.Sleep to 10.75,
            DetailMetric.Steps to 123_456.0,
            DetailMetric.Intensity to 1_234.0,
            DetailMetric.ActiveKcal to 4_321.0,
            DetailMetric.Distance to 123_400.0,
            DetailMetric.Weight to 112.4,
            DetailMetric.Vo2Max to 48.0,
            DetailMetric.FitnessAge to 48.8,
        )
        val day = LocalDate.of(2025, 9, 28)
        val state = AllMetricsUiState(today, values.mapValues { MetricReading(it.value, day) })
        assertWhole(
            mapOf(
                "values" to { Topics(state) },
                "no values" to { Topics(AllMetricsUiState(today)) },
            ),
        )
    }

    @Composable
    private fun Topics(state: AllMetricsUiState) = Column {
        AllMetrics.groups(showWeight = true).forEach { (topic, metrics) ->
            TopicCard(topic, metrics, state, onOpen = {})
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
