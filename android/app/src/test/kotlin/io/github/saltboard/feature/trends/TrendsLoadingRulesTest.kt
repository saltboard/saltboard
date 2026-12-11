// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.ui.UiState
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.Part
import io.github.saltboard.feature.trends.TrendsSamples.closedMonth
import io.github.saltboard.feature.trends.TrendsSamples.closedWeek
import io.github.saltboard.feature.trends.TrendsSamples.runningWeek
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
 * What a Week/Month page shows while parts are still loading (android/docs/architecture.md
 * section 3 "Per-card loading", docs/ux-empty-states.md section 5): pure rules of
 * [TrendsAggregator], [TrendsCardKind] and [PeriodHint], synthetic values ([TrendsSamples]).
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
        assertFalse(s.insightsPending)
        assertNotNull(s.steps.change)
        assertNotNull(s.steps.baseline)
        assertNotNull(s.weight)
        assertNotNull(s.fitness)
        TrendsCardKind.entries.forEach { assertFalse(it.name, s.showsSkeleton(it)) }
    }

    @Test
    fun changeLinesWaitForTheComparisonPeriod() {
        val s = summary(full.without(TrendsInput.PreviousDays, TrendsInput.PreviousSleep))
        assertNull(s.steps.change)
        assertTrue(s.steps.changePending)
        assertTrue(s.distance.changePending)
        assertTrue(s.activeKcal.changePending)
        assertTrue(s.restingHr.changePending)
        assertTrue(s.stress.changePending)
        assertTrue(s.bodyBattery.changePending)
        assertTrue(s.sleep.changePending)
        // A closed week compares its intensity minutes too.
        assertTrue(s.intensity.changePending)
        // The card's own parts are there: no skeleton.
        assertFalse(s.showsSkeleton(TrendsCardKind.Steps))
    }

    @Test
    fun usualLinesWaitForTheBaseline() {
        val s = summary(full.without(TrendsInput.Baseline))
        assertNull(s.steps.baseline)
        assertTrue(s.steps.baselinePending)
        assertTrue(s.restingHr.baselinePending)
        assertTrue(s.stress.baselinePending)
        assertFalse(s.steps.changePending)
        // The baseline also decides a new user: no hint yet.
        assertFalse(s.hintReady)
    }

    @Test
    fun aCardWithoutAValueWaitsForNoChangeLine() {
        val noDays = full.current.copy(days = Part.Loaded(emptyList<DailySummaryV2>()))
        val noReadings = full.copy(current = noDays)
            .without(TrendsInput.PreviousDays, TrendsInput.PreviousHrv, TrendsInput.Baseline)
        val s = summary(noReadings)
        // "—" cards: nothing to compare, so no placeholder that would collapse later.
        assertFalse(s.steps.changePending)
        assertFalse(s.steps.baselinePending)
        assertFalse(s.distance.changePending)
        assertFalse(s.restingHr.changePending)
        assertFalse(s.restingHr.baselinePending)
        assertFalse(s.stress.baselinePending)
        assertFalse(s.bodyBattery.changePending)
        assertFalse(s.intensity.changePending)
        // The nights' HRV has readings: its change still waits.
        assertTrue(s.hrv.changePending)
        val nights = full.current.copy(hrv = Part.Loaded(emptyList<HrvSummary>()))
        val noHrv = full.copy(current = nights).without(TrendsInput.PreviousHrv)
        assertFalse(summary(noHrv).hrv.changePending)
    }

    @Test
    fun aRunningPeriodWaitsForNoActivityOrIntensityChange() {
        val running = TrendsSamples.parts(week, runningWeek)
            .without(TrendsInput.PreviousActivities, TrendsInput.PreviousDays)
        val s = summary(running)
        // A running week is not compared with a full one.
        assertFalse(s.activities.changePending)
        assertFalse(s.intensity.changePending)
        assertTrue(s.steps.changePending)
        val closed = summary(full.without(TrendsInput.PreviousActivities))
        assertTrue(closed.activities.changePending)
        // A closed month compares its intensity per week.
        val month = TrendsSamples.parts(TrendsPeriod.Month, closedMonth)
        val monthly = summary(month.without(TrendsInput.PreviousDays), TrendsPeriod.Month)
        assertTrue(monthly.intensity.changePending)
    }

    @Test
    fun theWeightCardWaitsForBothPeriodsWeighIns() {
        assertNull(summary(full.without(TrendsInput.Weight)).weight)
        assertNull(summary(full.without(TrendsInput.PreviousWeight)).weight)
        assertNotNull(summary(full).weight)
    }

    @Test
    fun theFitnessCardWaitsForTheFitnessAgeAndBothPeriodsVo2Max() {
        assertNull(summary(full.without(TrendsInput.FitnessAge)).fitness)
        assertNull(summary(full.without(TrendsInput.PreviousMaxMetrics)).fitness)
        assertNull(summary(full.without(TrendsInput.MaxMetrics)).fitness)
    }

    @Test
    fun theInsightsWaitForTheirFourParts() {
        val inputs = listOf(
            TrendsInput.Days,
            TrendsInput.Sleep,
            TrendsInput.MaxMetrics,
            TrendsInput.PreviousMaxMetrics,
        )
        for (input in inputs) {
            val s = summary(full.without(input))
            assertTrue(input.name, s.insightsPending)
            assertTrue(input.name, s.insights.isEmpty())
        }
        // The others do not hold them.
        assertFalse(summary(full.without(TrendsInput.Hrv, TrendsInput.Weight)).insightsPending)
    }

    @Test
    fun theHintWaitsForTheComparisonWeighIns() {
        // A scale-only week: weigh-ins and nothing else.
        val empty = PeriodParts(
            range = closedWeek,
            days = Part.Loaded(emptyList()),
            sleep = Part.Loaded(emptyList()),
            hrv = Part.Loaded(emptyList()),
            activities = Part.Loaded(emptyList()),
            maxMetrics = Part.Loaded(emptyList()),
            weight = full.current.weight,
        )
        val scaleOnly = full.copy(current = empty)
        val waiting = summary(scaleOnly.without(TrendsInput.PreviousWeight))
        // Without the Weight card the week looks empty, but it is not decided yet.
        assertTrue(waiting.isEmpty)
        assertFalse(waiting.hintReady)
        assertNull(hint(waiting))
        assertTrue(waiting.showsSkeleton(TrendsCardKind.Totals))
        assertTrue(waiting.showsSkeleton(TrendsCardKind.Calendar))
        // The other empty frames do not depend on the weigh-ins.
        assertFalse(waiting.showsSkeleton(TrendsCardKind.Steps))

        val settled = summary(scaleOnly)
        assertFalse(settled.isEmpty)
        assertTrue(settled.hintReady)
        assertNull(hint(settled))
        assertFalse(settled.showsSkeleton(TrendsCardKind.Totals))
    }

    @Test
    fun anEmptySettledWeekShowsItsHintAndEmptyFrames() {
        val nothing = PeriodParts(
            range = closedWeek,
            days = Part.Loaded(emptyList()),
            sleep = Part.Loaded(emptyList()),
            hrv = Part.Loaded(emptyList()),
            activities = Part.Loaded(emptyList()),
            maxMetrics = Part.Loaded(emptyList()),
            weight = Part.Loaded(WeightHistory(emptyList(), null)),
        )
        val s = summary(full.copy(current = nothing))
        assertTrue(s.isEmpty)
        assertEquals(PeriodHint.NoWatchData, hint(s))
        assertFalse(s.showsSkeleton(TrendsCardKind.Totals))
    }

    @Test
    fun eachCardWaitsForItsOwnParts() {
        val s = summary(full.without(TrendsInput.Sleep, TrendsInput.Activities))
        assertTrue(s.showsSkeleton(TrendsCardKind.Sleep))
        assertTrue(s.showsSkeleton(TrendsCardKind.Totals))
        assertTrue(s.showsSkeleton(TrendsCardKind.Calendar))
        assertFalse(s.showsSkeleton(TrendsCardKind.Steps))
        assertFalse(s.showsSkeleton(TrendsCardKind.Hrv))
        assertFalse(s.showsSkeleton(TrendsCardKind.RestingHr))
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
            maxMetrics = Part.Failed(offline),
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
