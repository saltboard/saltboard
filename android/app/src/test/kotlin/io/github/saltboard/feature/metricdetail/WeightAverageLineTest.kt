// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.LocaleRule
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the Weight card says about its 14-day average line (docs/ux-metric-detail.md "Weight"): the
 * legend and TalkBack name it only when it is drawn; else a text says why there is none, once every
 * day of the range was read. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class WeightAverageLineTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-GB")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-05")
    private var shown by mutableStateOf<MetricDetailUiState?>(null)
    private var chosen by mutableStateOf(CompositionMetric.Weight)

    /** [value] on each of the days [ago] before today. */
    private fun readings(value: Double, vararg ago: Long) =
        ago.associate { today.minusDays(it) to value }

    private fun state(weights: Map<LocalDate, Double>, range: DetailRange = DetailRange.D30) =
        MetricDetailUiState(
            metric = DetailMetric.Weight,
            date = today,
            today = today,
            range = range,
            history = HistoryData(primary = weights),
            historyLoading = false,
            readBlocks = blocks(today, range),
        )

    /** The first days of the blocks that the page of [day] needs. */
    private fun blocks(day: LocalDate, range: DetailRange = DetailRange.D30): Set<LocalDate> =
        MetricDetailMath.chunks(
            MetricDetailMath.fetchWindow(day, range),
            DetailMetric.Weight.source.chunkDays,
            today,
        ).map { it.start }.toSet()

    private fun show(state: MetricDetailUiState) {
        if (shown == null) {
            compose.setContent {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    shown?.let { WeightHistoryCard(it, chosen, {}, {}, {}) }
                }
            }
        }
        shown = state
        compose.waitForIdle()
    }

    private fun assertLine(latest: String) {
        compose.onAllNodesWithText(LEGEND).assertCountEquals(1)
        compose.onAllNodesWithText(NO_LINE).assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Latest 14-day average: $latest.", true)
            .assertCountEquals(1)
    }

    /** No line in the legend or for TalkBack; the text that says why only when [explained]. */
    private fun assertNoLine(explained: Boolean = true) {
        compose.onAllNodesWithText(LEGEND).assertCountEquals(0)
        compose.onAllNodesWithText(NO_LINE).assertCountEquals(if (explained) 1 else 0)
        compose.onAllNodesWithContentDescription("Latest", substring = true).assertCountEquals(0)
    }

    @Test
    fun exactlyThreeReadingsAreNoLine() {
        show(state(readings(80.4, 1, 5, 10)))
        assertNoLine()
    }

    @Test
    fun oneAverageOnSevenDaysIsNoLine() {
        // Averages 1 and 7 days ago: a line on 30D, one of them on 7D.
        val weights = readings(80.4, 1, 7, 10, 12)
        show(state(weights))
        assertLine("80.4 kilograms")
        show(state(weights, DetailRange.D7))
        assertNoLine()
    }

    @Test
    fun averagesFarApartAreNoLine() {
        show(state(readings(80.4, 1, 2, 3, 27, 28, 29)))
        assertNoLine()
    }

    /** The end of the line, not the average of the range. */
    @Test
    fun talkBackReadsTheLatestAverage() {
        show(state(readings(82.0, 8, 9, 16, 17, 18) + readings(80.0, 1, 2, 3)))
        assertLine("80.8 kilograms")
    }

    /** Days that load or failed may hold the readings of a line; what is under it never moves. */
    @Test
    fun theTextWaitsForEveryDayAndKeepsItsRoom() {
        val few = state(readings(80.4, 1, 5, 10))
        val partly = few.copy(readBlocks = few.readBlocks - few.readBlocks.min())
        show(partly.copy(historyLoading = true))
        assertNoLine(explained = false)
        val loading = topOfNumbers()
        show(partly.copy(failedChunks = 1))
        assertNoLine(explained = false)
        assertEquals("failed", loading, topOfNumbers(), 0f)
        show(few)
        assertNoLine()
        assertEquals("loaded", loading, topOfNumbers(), 0f)
    }

    @Test
    fun aPullKeepsTheText() {
        val few = state(readings(80.4, 1, 5, 10))
        show(few)
        assertNoLine()
        show(few.copy(historyLoading = true))
        assertNoLine()
    }

    /** A swipe draws the next day from memory, before the blocks of its range are read. */
    @Test
    fun aDayWithUnreadBlocksSaysNothingAboutALine() {
        val shownDay = state(emptyMap())
        val day = shownDay.readBlocks.min()
        val next = shownDay.copy(history = HistoryData(primary = mapOf(day to 80.4))).page(day)
        show(next)
        assertNoLine(explained = false)
        show(next.copy(readBlocks = next.readBlocks + blocks(day)))
        assertNoLine()
    }

    /** The days before a range on the first day of a block may hold the readings of a line. */
    @Test
    fun theTextWaitsForTheDaysBeforeTheBlock() {
        val day = LocalDate.parse("2026-01-16")
        val start = LocalDate.parse("2025-12-18")
        val inRange = mapOf(start.plusDays(1) to 80.0, start.plusDays(3) to 80.0)
        val waiting = state(inRange).page(day).copy(readBlocks = setOf(start))
        show(waiting)
        assertNoLine(explained = false)
        val none = AverageDays(read = waiting.daysBeforeBlocks()!!.days().toSet())
        show(waiting.copy(averageDays = none))
        assertNoLine()
        val before = mapOf(start.minusDays(4) to 83.0, start.minusDays(2) to 83.0)
        show(waiting.copy(averageDays = none.copy(history = HistoryData(before))))
        assertLine("81.5 kilograms")
        // The line alone counts them.
        compose.onAllNodesWithContentDescription("Maximum, 80.0 kilograms").assertCountEquals(1)
        compose.onAllNodesWithContentDescription("2 weigh-ins").assertCountEquals(1)
    }

    /** One reading of a value is no line, whatever lies before the block: the text is there. */
    @Test
    fun theTextWaitsForNothingWithOneReading() {
        val day = LocalDate.parse("2026-01-16")
        val start = LocalDate.parse("2025-12-18")
        val one = mapOf(start.plusDays(1) to 80.0)
        show(state(one).page(day).copy(readBlocks = setOf(start)))
        assertNoLine()
        // Body fat measured once among more weigh-ins: the weight waits, the body fat does not.
        val history = HistoryData(one + (start.plusDays(3) to 80.0), bodyFat = one)
        show(state(emptyMap()).page(day).copy(history = history, readBlocks = setOf(start)))
        assertNoLine(explained = false)
        chosen = CompositionMetric.BodyFat
        compose.waitForIdle()
        assertNoLine()
    }

    /** A line of the days that are there is drawn while others load. */
    @Test
    fun aLineShowsWhileOtherDaysLoad() {
        show(state(readings(80.4, 1, 2, 3, 4)).copy(historyLoading = true))
        assertLine("80.4 kilograms")
    }

    /** Manual entries have a weight and no body fat: each value has a line of its own readings. */
    @Test
    fun manualEntriesCountForTheWeightAlone() {
        val weights = readings(80.4, 1, 2, 3, 4, 5, 6)
        val withFat = state(weights).run {
            copy(history = history.copy(bodyFat = readings(25.1, 2, 4, 6)))
        }
        show(withFat)
        assertLine("80.4 kilograms")
        chosen = CompositionMetric.BodyFat
        compose.waitForIdle()
        assertNoLine()
        show(
            state(weights).run {
                copy(history = history.copy(bodyFat = readings(25.1, 1, 2, 4, 6)))
            },
        )
        assertLine("25.1%")
    }

    /** Where the numbers under the legend start, in px. */
    private fun topOfNumbers(): Float =
        compose.onNodeWithContentDescription("Minimum, 80.4 kilograms").fetchSemanticsNode()
            .positionInRoot.y

    private companion object {
        const val LEGEND = "14-day average"
        const val NO_LINE =
            "Too few readings close together in this range for a 14-day average line."
    }
}
