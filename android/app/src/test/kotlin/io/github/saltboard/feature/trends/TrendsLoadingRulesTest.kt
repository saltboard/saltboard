// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.ui.UiState
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.repository.Part
import io.github.saltboard.feature.trends.TrendsSamples.closedWeek
import io.github.saltboard.feature.trends.TrendsSamples.today
import io.github.saltboard.feature.trends.TrendsSamples.without
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a page of Trends shows while parts are still loading (android/docs/architecture.md
 * section 3 "Per-card loading", docs/ux-empty-states.md section 5): pure rules of
 * [TrendsAggregator], [TrendsCard] and [PeriodHint], synthetic values ([TrendsSamples]).
 */
class TrendsLoadingRulesTest {
    private val week = TrendsPeriod.Week
    private val full = TrendsSamples.parts(week, closedWeek)

    private fun summary(parts: TrendsParts, period: TrendsPeriod = week) =
        TrendsSamples.summary(period, parts)

    @Test
    fun aFullPageWaitsForNothing() {
        val s = summary(full)
        assertTrue(s.pending.isEmpty())
        assertTrue(s.hintReady)
        assertNotNull(s.steps.change)
        assertNotNull(s.restingHr.usual)
        assertNotNull(s.changes)
        assertFalse(s.changesPending)
        assertNotNull(s.weight)
        TrendsInput.own.forEach { assertFalse(it.name, s.showsSkeleton(it)) }
    }

    @Test
    fun theComparisonWaitsForThePeriodBefore() {
        val s = summary(full.without(TrendsInput.PreviousDays))
        assertNull(s.steps.change)
        assertTrue(s.steps.changePending)
        assertNull(s.changes)
        assertTrue(s.changesPending)
        assertTrue(s.shows(TrendsCard.Compared, unreachable = false))
        // The card's own parts are there: no skeleton.
        assertFalse(s.showsSkeleton(TrendsInput.Days))
        // The steps compare with the days alone, the card with every part it reads.
        val nights = summary(full.without(TrendsInput.PreviousSleep))
        assertFalse(nights.steps.changePending)
        assertTrue(nights.changesPending)
    }

    @Test
    fun theWordsAboutYourUsualWaitForTheBaseline() {
        val s = summary(full.without(TrendsInput.Baseline))
        assertNull(s.restingHr.usual)
        assertTrue(s.restingHr.usualPending)
        assertTrue(s.stress.usualPending)
        assertTrue(s.bodyBattery.high.usualPending)
        assertFalse(s.steps.changePending)
        // The baseline also decides a new user: no hint yet.
        assertFalse(s.hintReady)
    }

    @Test
    fun aCardWithoutAValueWaitsForNoComparison() {
        val noDays = full.current.copy(days = Part.Loaded(emptyList<DailySummaryV2>()))
        val s = summary(
            full.copy(current = noDays).without(TrendsInput.PreviousDays, TrendsInput.Baseline),
        )
        // "—" cards: nothing to compare, so no placeholder that would collapse later.
        assertFalse(s.steps.changePending)
        assertFalse(s.restingHr.usualPending)
        assertFalse(s.stress.usualPending)
        assertFalse(s.bodyBattery.high.usualPending)
    }

    /** Most periods have no weigh-in: a row that comes is better than one that goes again. */
    @Test
    fun theWeightRowHasNoPlaceBeforeItsWeighIn() {
        val waiting = summary(full.without(TrendsInput.Weight))
        assertNull(waiting.weight)
        assertFalse(waiting.shows(TrendsCard.Weight, unreachable = false))
        assertTrue(summary(full).shows(TrendsCard.Weight, unreachable = false))
    }

    @Test
    fun aPeriodWithOnlyAWeighInIsNotEmpty() {
        val empty = PeriodParts(
            range = closedWeek,
            days = Part.Loaded(emptyList()),
            sleep = Part.Loaded(emptyList()),
            hrv = Part.Loaded(emptyList()),
            activities = Part.Loaded(emptyList()),
            weight = full.current.weight,
        )
        val scaleOnly = full.copy(current = empty)
        val waiting = summary(scaleOnly.without(TrendsInput.Weight))
        // Without the weigh-in the week looks empty, but it is not decided yet.
        assertTrue(waiting.isEmpty)
        assertFalse(waiting.hintReady)
        assertNull(hint(waiting))
        assertTrue(waiting.showsSkeleton(TrendsInput.Days))

        val settled = summary(scaleOnly)
        assertFalse(settled.isEmpty)
        assertTrue(settled.hintReady)
        assertNull(hint(settled))
        assertFalse(settled.showsSkeleton(TrendsInput.Days))
    }

    @Test
    fun anEmptySettledWeekShowsItsHintAndEmptyFrames() {
        val nothing = PeriodParts(
            range = closedWeek,
            days = Part.Loaded(emptyList()),
            sleep = Part.Loaded(emptyList()),
            hrv = Part.Loaded(emptyList()),
            activities = Part.Loaded(emptyList()),
            weight = Part.Loaded(WeightHistory(emptyList(), null)),
        )
        val s = summary(full.copy(current = nothing))
        assertTrue(s.isEmpty)
        assertEquals(PeriodHint.NoWatchData, hint(s))
        assertFalse(s.showsSkeleton(TrendsInput.Days))
        // Nothing to compare and no sports: these two leave instead of standing empty.
        assertFalse(s.shows(TrendsCard.Compared, unreachable = false))
        assertFalse(s.shows(TrendsCard.Sports, unreachable = false))
        assertTrue(s.shows(TrendsCard.Steps, unreachable = false))
    }

    @Test
    fun eachCardWaitsForItsOwnParts() {
        val s = summary(full.without(TrendsInput.Sleep, TrendsInput.Activities))
        assertTrue(s.showsSkeleton(TrendsInput.Sleep))
        assertTrue(s.showsSkeleton(TrendsInput.Activities))
        assertFalse(s.showsSkeleton(TrendsInput.Days))
        assertFalse(s.showsSkeleton(TrendsInput.Hrv))
    }

    @Test
    fun aFailedPartNamesTheHintBeforeTheLoadEnds() {
        val offline = GarminException.Network(IOException("offline"))
        val failed = PeriodParts(
            range = closedWeek,
            days = Part.Failed(offline),
            sleep = Part.Failed(offline),
            hrv = Part.Failed(offline),
            activities = Part.Failed(offline),
            weight = Part.Failed(offline),
        )
        val s = summary(full.copy(current = failed))
        assertEquals(offline, s.failed.error)
        // No error on the state yet (the load has not ended): the part's error names it.
        assertEquals(PeriodHint.Offline, hint(s))
    }

    /** The hint of a page of [summary] with no error on the state and nothing loading. */
    private fun hint(summary: TrendsSummary): PeriodHint? = PeriodHint.of(
        TrendsUiState(week, summary.range, today, content = UiState(data = summary)),
    )
}
