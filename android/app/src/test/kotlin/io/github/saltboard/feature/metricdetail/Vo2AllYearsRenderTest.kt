// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.assertReadsOnly
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The VO2max detail on the All range (docs/ux-fitness-metrics.md section 3) as shown and as
 * TalkBack reads it: the sport in the header, the yearly medians, the change between years, "Show
 * earlier" with its states and the way to a sport that is over. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class Vo2AllYearsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-05")
    private var shown by mutableStateOf(state())
    private var earlierTaps = 0
    private var sport: Vo2Sport? = null

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-GB")))
    }

    @After
    fun tearDown() {
        AppLocale.unload()
    }

    private fun string(id: Int, vararg args: Any): String = compose.activity.getString(id, *args)

    /** Monthly running estimates of three years, each year 1.5 above the one before. */
    private fun state() = MetricDetailUiState(
        metric = DetailMetric.Vo2Max,
        date = today,
        today = today,
        range = DetailRange.All,
        history = HistoryData(
            primary = (0L..35L).map { LocalDate.parse("2024-01-10").plusMonths(it) }
                .filter { !it.isAfter(today) }
                .associateWith { 40.0 + 1.5 * (it.year - 2024) },
        ),
        historyLoading = false,
        readBlocks = blocksFrom(Vo2Blocks.usualStart(today)),
    )

    /** The first days of the blocks from [day] to today. */
    private fun blocksFrom(day: LocalDate): Set<LocalDate> =
        MetricDetailMath.chunks(DateRange(day, today), BLOCK_DAYS, today).map { it.start }.toSet()

    /** [state] with everything back to [day] read. */
    private fun searchedTo(day: LocalDate) =
        state().copy(vo2Earlier = Vo2Earlier(readFrom = day), readBlocks = blocksFrom(day))

    private fun show(state: MetricDetailUiState = state()) {
        shown = state
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    FitnessHero(shown)
                    FitnessHistoryCard(
                        shown,
                        onRange = {},
                        onSport = { sport = it },
                        onShowDay = {},
                        onShowEarlier = { earlierTaps++ },
                    )
                }
            }
        }
    }

    @Test
    fun theHeaderNamesTheSportAndTheMediansReadAsOne() {
        show()
        compose.onNodeWithContentDescription("History, running · ", substring = true)
            .assertExists()
        val medians = "Typical value per year, 2024: 40.0, 2025: 41.5, 2026: 43.0"
        compose.onNode(hasContentDescription(medians), useUnmergedTree = true)
            .fetchSemanticsNode()
            .assertReadsOnly(medians)
        compose.onNode(
            hasContentDescription(
                "3.0 higher from 2024 to 2026 (typical value per year)",
                substring = true,
            ),
        ).assertExists()
        // The last change of 1 adds nothing to them.
        compose.onNodeWithContentDescription("Changed from", substring = true)
            .assertDoesNotExist()
        compose.onNodeWithText(
            "3.0 from 2024 to 2026 (typical value per year)",
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test
    fun showEarlierLoadsFailsAndOffersItselfAgain() {
        show()
        val label = string(R.string.fitness_vo2_show_earlier)
        compose.onNodeWithText(label).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, earlierTaps)

        // The loading wave never ends, so the clock moves by hand while it shows.
        compose.mainClock.autoAdvance = false
        shown = state().copy(vo2Earlier = Vo2Earlier(loading = true))
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(FRAMES_MILLIS)
        compose.onNodeWithText(string(R.string.fitness_vo2_loading_earlier)).assertIsNotEnabled()

        shown = state().copy(vo2Earlier = Vo2Earlier(error = GarminException.RateLimited(30)))
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(FRAMES_MILLIS)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText(string(R.string.error_rate_limited)).assertExists()
        compose.onNodeWithText(label).assertIsEnabled()
    }

    @Test
    fun afterAnEmptyYearItSaysWhatWasSearchedAndTheSearchCanGoOn() {
        fun date(day: LocalDate) = Format.date(day, DateSkeleton.DAY_MONTH_YEAR)
        val first = date(LocalDate.parse("2024-01-10"))
        val empty = Vo2Blocks.usualStart(today).minusDays(364)
        show(searchedTo(empty))
        compose.onNodeWithText(string(R.string.fitness_vo2_first_estimate, first, date(empty)))
            .assertExists()
        compose.onNodeWithText(string(R.string.fitness_vo2_show_earlier)).assertIsEnabled()

        val end = blocksFrom(Vo2Blocks.OLDEST).min()
        shown = searchedTo(end)
        compose.onNodeWithText(string(R.string.fitness_vo2_first_estimate, first, date(end)))
            .assertExists()
        compose.onNodeWithText(string(R.string.fitness_vo2_show_earlier)).assertDoesNotExist()
    }

    @Test
    fun aComparisonWaitsForAllItsDays() {
        val half = state().readBlocks.filter { it.isAfter(today.minusDays(120)) }.toSet()
        show(state().copy(readBlocks = half))
        compose.onNodeWithContentDescription("Typical value", substring = true)
            .assertDoesNotExist()
        shown = state()
        compose.onNodeWithContentDescription("Typical value of the last 90 days", substring = true)
            .assertExists()
    }

    @Test
    fun anOldRideIsAButtonUnderAllYearsNotASwitch() {
        val old = state()
        show(old.copy(history = old.history.copy(secondary = mapOf(today.minusDays(900) to 45.0))))
        compose.onNodeWithText(string(R.string.fitness_cycling)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.fitness_vo2_show_cycling)).performClick()
        assertEquals(Vo2Sport.Cycling, sport)

        val recent = mapOf(today.minusDays(30) to 45.0)
        shown = old.copy(history = old.history.copy(secondary = recent))
        compose.onNodeWithText(string(R.string.fitness_cycling)).assertExists()
        compose.onNodeWithText(string(R.string.fitness_vo2_show_cycling)).assertDoesNotExist()
    }

    @Test
    fun withoutAnyEstimateEarlierYearsStayReachable() {
        show(state().copy(history = HistoryData()))
        compose.onNodeWithText(string(R.string.fitness_vo2_show_earlier)).assertIsEnabled()
        val searched =
            Format.date(Vo2Blocks.usualStart(today), DateSkeleton.DAY_MONTH_YEAR)
        compose.onNodeWithText(string(R.string.fitness_vo2_none_found, searched)).assertExists()
    }

    private companion object {
        const val BLOCK_DAYS = 28

        /** A few frames: enough to compose a new state. */
        const val FRAMES_MILLIS = 100L
    }
}
