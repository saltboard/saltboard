// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.core.metric.ClockWindow
import io.github.saltboard.core.metric.CoachNight
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.SleepCoach
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.talkBackText
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads on the metric details (#278): the heroes, the Sleep Coach figures, the
 * composition change and the History header once, with units in words and everything they show;
 * the heroes stay polite live regions and the header a heading. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class MetricDetailTalkBackTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-GB")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-05")

    @Test
    fun theHeroReadsTheValueAndTheChangeAgainstTheUsual() {
        val usual = (1L..28L).associate { today.minusDays(it) to 50.0 }
        show { HeroRow(state(DetailMetric.HeartRate, usual + (today to 58.0))) {} }
        val hero = node("58 beats per minute")
        val spoken = hero.talkBackText()
        hero.assertReadsOnly(spoken)
        // The line under the value is part of what is read, not only of what is drawn.
        assertTrue(spoken, "8, higher than your usual (50)" in spoken)
        assertPolite(hero)
    }

    @Test
    fun theSleepHeroReadsItsDurationInWords() {
        val history = HistoryData(
            primary = mapOf(today to 7.5),
            labels = mapOf(today to "GOOD"),
        )
        show { HeroRow(state(DetailMetric.Sleep).copy(history = history)) {} }
        val hero = node("7 hours 30 minutes")
        hero.assertReadsOnly(hero.talkBackText())
        assertPolite(hero)
    }

    @Test
    fun theWeightHeroReadsItsMassesInWords() {
        val weighIn = WeightEntry(
            calendarDate = "2026-12-03",
            weight = 80_400.0,
            bodyFat = 25.1,
            muscleMass = 41_600.0,
        )
        show { HeroRow(state(DetailMetric.Weight).copy(weighIns = listOf(weighIn))) {} }
        val hero = node("80.4 kilograms")
        val spoken = hero.talkBackText()
        hero.assertReadsOnly(spoken)
        assertTrue(spoken, "Muscle 41.6 kilograms" in spoken)
        assertPolite(hero)
    }

    @Test
    fun theFitnessHeroReadsItsUnitInWords() {
        val history = HistoryData(
            primary = mapOf(today.minusDays(9) to 42.2),
            display = mapOf(today.minusDays(9) to 42.0),
        )
        show { FitnessHero(state(DetailMetric.Vo2Max).copy(history = history)) }
        val hero = node("42 millilitres per kilogram per minute")
        hero.assertReadsOnly(hero.talkBackText())
        assertPolite(hero)
    }

    /** The arrow of a change is drawn only, so its direction is read in words. */
    @Test
    fun theFitnessHeroReadsWhetherTheValueWentUp() {
        val days = (0L..2L).map { today.minusDays(it * 7) }
        val values = days.associateWith { 42.2 } + days.associate { it.minusDays(90) to 40.5 }
        val read = MetricDetailMath.chunks(DateRange.lastDays(today, 180), 28, today)
        show {
            FitnessHero(
                state(DetailMetric.Vo2Max).copy(
                    history = HistoryData(primary = values),
                    readBlocks = read.map { it.start }.toSet(),
                ),
            )
        }
        val hero = node("1.7 higher compared with the 90 days before")
        val spoken = hero.talkBackText()
        hero.assertReadsOnly(spoken)
        assertTrue(spoken, "Typical value of the last 90 days 42.2, before 40.5" in spoken)
    }

    @Test
    fun theFitnessHeroReadsWhetherTheValueWentDown() {
        val values = mapOf(today.minusDays(29) to 38.0, today to 36.5)
        show {
            FitnessHero(
                state(DetailMetric.FitnessAge).copy(history = HistoryData(primary = values)),
            )
        }
        val hero = node("1.5 lower in 30 days")
        hero.assertReadsOnly(hero.talkBackText())
    }

    @Test
    fun theSleepCoachReadsItsTimesInWords() {
        val coach = SleepCoach(
            night = CoachNight.Tonight,
            needMinutes = 460,
            baselineMinutes = 480,
            bedtime = ClockWindow(LocalTime.of(22, 40), LocalTime.of(23, 0)),
            reasons = emptyList(),
            timing = null,
        )
        show { SleepCoachCard(coach, today) }
        val figures = node("Garmin sleep need")
        val spoken = figures.talkBackText()
        figures.assertReadsOnly(spoken)
        assertTrue(spoken, "Garmin sleep need 7 hours 40 minutes" in spoken)
        assertTrue(spoken, "20 minutes less than your baseline of 8 hours" in spoken)
    }

    @Test
    fun aCompositionChangeReadsItsMassInWords() {
        // Three weigh-ins at each end of 90 days: 2.4 kg less fat, the same muscle.
        val early = (0L..2L).map { today.minusDays(80 + it) }
        val late = (0L..2L).map { today.minusDays(it) }
        val history = HistoryData(
            primary = early.associateWith { 80.0 } + late.associateWith { 77.6 },
            bodyFat = early.associateWith { 25.0 } + late.associateWith { 22.680412 },
        )
        show {
            CompositionChangeCard(
                state(DetailMetric.Weight).copy(range = DetailRange.D90, history = history),
            )
        }
        node("Fat mass, ").assertReadsOnly("Fat mass, 2.4 kilograms lower")
        node("Weight, ").assertReadsOnly("Weight, 2.4 kilograms lower")
    }

    /** While the value loads the hero says so; "no data" is only for a day that has none (#285). */
    @Test
    fun aLoadingHeroDoesNotSayNoData() {
        show { HeroRow(state(DetailMetric.HeartRate).copy(historyLoading = true)) {} }
        val hero = node("loading")
        val spoken = hero.talkBackText()
        hero.assertReadsOnly(spoken)
        assertTrue(spoken, spoken.endsWith(", loading"))
        assertPolite(hero)
    }

    /** The fitness heroes too: "loading", then the reason when there is no value. */
    @Test
    fun aFitnessHeroSaysThatItLoadsAndThatThereIsNoValue() {
        var shown by mutableStateOf(state(DetailMetric.Vo2Max).copy(historyLoading = true))
        show { FitnessHero(shown) }
        val loading = node(", loading")
        loading.assertReadsOnly(loading.talkBackText())
        assertPolite(loading)

        shown = state(DetailMetric.Vo2Max)
        val none = compose.activity.getString(R.string.fitness_vo2_none)
        val empty = node(none)
        empty.assertReadsOnly(empty.talkBackText())
        assertPolite(empty)
        // The same node, so its live region announces the change.
        assertEquals(loading.id, empty.id)
    }

    /** A day and a range that Garmin did not answer for are unknown, not empty. */
    @Test
    fun aHistoryThatCouldNotBeLoadedSaysNothingAboutItsDays() {
        var shown by mutableStateOf(state(DetailMetric.Sleep))
        show { EmptyPage(shown) }
        val notLoaded = compose.activity.getString(R.string.reason_not_loaded)
        // One with a Day card, two without, one of them with a card of its own.
        for (metric in listOf(DetailMetric.Sleep, DetailMetric.Spo2, DetailMetric.FitnessAge)) {
            shown = state(metric).copy(failedChunks = 1)
            compose.waitForIdle()
            val hero = node(", $notLoaded")
            assertTrue(hero.talkBackText(), hero.talkBackText().endsWith(", $notLoaded"))
            hero.assertReadsOnly(hero.talkBackText())
            assertEquals("$metric", listOf(notLoaded), chartTexts())

            val (heroText, chart) = if (metric == DetailMetric.FitnessAge) {
                string(R.string.fitness_age_none) to listOf(string(R.string.metric_empty_range))
            } else {
                string(R.string.metric_gap_not_synced) to listOf(
                    string(
                        R.string.metric_empty_range_days,
                        string(metric.titleRes()),
                        DetailRange.D30.days,
                    ),
                    string(R.string.metric_empty_range_hint),
                )
            }
            shown = state(metric)
            compose.waitForIdle()
            assertTrue("$metric", node(heroText).talkBackText().endsWith(", $heroText"))
            assertEquals("$metric", chart, chartTexts())
        }
    }

    /** The hero and the History card of [state], without a value. */
    @Composable
    private fun EmptyPage(state: MetricDetailUiState) = Column {
        HeroRow(state) {}
        if (state.metric.isFitnessEstimate) {
            FitnessHistoryCard(state, {}, {}, {}, {})
        } else {
            HistoryCard(state, emptyList(), hasValues = false, onRange = {}, onShowDay = {})
        }
    }

    /** What the empty chart says, of all the texts it can say. */
    private fun chartTexts(): List<String> {
        val words = listOf(
            string(R.string.reason_not_loaded),
            string(R.string.metric_empty_range),
            string(R.string.metric_empty_range_hint),
        )
        return compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
            .fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].map { it.text } }
            .firstOrNull { texts -> texts.any { it in words } }
            .orEmpty()
    }

    private fun string(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    @Test
    fun theHistoryTilesReadTheirUnitsInWords() {
        val history = mapOf(today to 58.0, today.minusDays(1) to 52.0)
        assertTilesRead(DetailMetric.HeartRate, history, "Minimum, 52 beats per minute")
    }

    @Test
    fun theSleepHistoryTilesReadTheirDurationsInWords() {
        val history = mapOf(today to 7.5, today.minusDays(1) to 6.2)
        assertTilesRead(DetailMetric.Sleep, history, "Minimum, 6 hours 12 minutes")
    }

    private fun assertTilesRead(
        metric: DetailMetric,
        values: Map<LocalDate, Double>,
        expected: String,
    ) {
        val state = state(metric, values)
        val points = MetricDetailMath.series(metric, state.history, state.date, state.range)
        show { HistoryCard(state, points, hasValues = true, onRange = {}, onShowDay = {}) }
        node(expected).assertReadsOnly(expected)
    }

    @Test
    fun theHistoryHeaderIsOneHeading() {
        show { HistoryHeader("6 Nov – 5 Dec") }
        val header = node("History, ")
        header.assertReadsOnly("History, 6 Nov – 5 Dec")
        assertTrue(header.config.contains(SemanticsProperties.Heading))
    }

    private fun state(metric: DetailMetric, values: Map<LocalDate, Double> = emptyMap()) =
        MetricDetailUiState(
            metric = metric,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = HistoryData(primary = values),
            historyLoading = false,
        )

    private fun assertPolite(node: SemanticsNode) = assertEquals(
        LiveRegionMode.Polite,
        node.config.getOrNull(SemanticsProperties.LiveRegion),
    )

    private fun show(content: @Composable () -> Unit) {
        compose.setContent { SaltboardTheme(darkTheme = false, dynamicColor = false) { content() } }
    }

    /** The node whose description holds [part], as accessibility gets it. */
    private fun node(part: String): SemanticsNode = compose.onNode(
        hasContentDescription(part, substring = true),
        useUnmergedTree = true,
    ).fetchSemanticsNode()
}
