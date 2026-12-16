// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.feature.trends.TrendsSamples.failing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A part that failed with nothing cached is unknown, not empty (#144): its cards show their own
 * failure, never 0 or "no readings"; no change line compares with a failed comparison part, and
 * no insight is read from a failed part. Synthetic pages of [TrendsSamples].
 */
class TrendsFailedPartsTest {
    private val week = TrendsSamples.closedWeek
    private val full = TrendsSamples.parts(TrendsPeriod.Week, week)

    private fun summary(parts: TrendsParts, period: TrendsPeriod = TrendsPeriod.Week) =
        TrendsSamples.summary(period, parts)

    private fun hint(s: TrendsSummary): PeriodHint? = PeriodHint.classify(
        hasSummary = true,
        isEmpty = s.isEmpty,
        isCurrent = false,
        loading = false,
        error = s.failed.error,
        failedAny = s.failed.any,
        settled = s.hintReady,
    )

    @Test
    fun offlineOnAnUncachedPeriodLeavesTheFailedCardsToTheHintCard() {
        val s = summary(full.failing(*TrendsInput.entries.toTypedArray()))
        assertTrue(s.isEmpty)
        assertTrue(s.hintReady)
        assertEquals(TrendsInput.own, s.failed.inputs)
        assertEquals(TrendsSamples.offline, s.failed.error)
        val hint = hint(s)
        assertEquals(PeriodHint.Offline, hint)
        assertTrue(hint!!.isError)
        for (kind in TrendsCardKind.entries) {
            assertTrue(kind.name, s.cardFailed(kind))
            assertFalse(kind.name, s.showsSkeleton(kind))
            assertTrue(kind.name, s.leftOut(kind, unreachable = true))
        }
        for (input in listOf(TrendsInput.Activities, TrendsInput.MaxMetrics, TrendsInput.Weight)) {
            assertFalse(input.name, s.showsFailure(input, unreachable = true))
        }
        assertFalse(s.insightsPending)
        assertTrue(s.insights.isEmpty())
        assertNull(s.steps.change)
        assertFalse(s.steps.changePending)
        assertNull(s.activities.timeChange)
        assertNull(s.vo2max)
        assertNull(s.weight)
        assertNull(s.fitness)
    }

    @Test
    fun aFailedCardShowsItsSkeletonUntilThePageIsKnownToBeReachable() {
        // Offline: the daily summaries have failed, the other parts are still on their way.
        val s = summary(
            TrendsParts.of(TrendsPeriod.Week, week).failing(TrendsInput.Days, TrendsInput.Weight),
        )
        assertTrue(s.isEmpty)
        assertFalse(s.hintReady)
        assertNull(hint(s))
        for (kind in TrendsCardKind.entries) assertTrue(kind.name, s.showsSkeleton(kind))
        // Below the fold, the failed Weight card waits for the hint too.
        assertFalse(s.showsFailure(TrendsInput.Weight, unreachable = false))
    }

    @Test
    fun oneFailedPartFailsOnlyItsOwnCards() {
        val s = summary(full.failing(TrendsInput.Sleep))
        assertFalse(s.isEmpty)
        assertNull(hint(s))
        assertEquals(listOf(TrendsInput.Sleep), s.failed.inputs)
        assertTrue(s.cardFailed(TrendsCardKind.Sleep))
        assertFalse(s.showsSkeleton(TrendsCardKind.Sleep))
        assertFalse(s.leftOut(TrendsCardKind.Sleep, unreachable = false))
        assertFalse(s.showsFailure(TrendsInput.Weight, unreachable = false))
        for (kind in TrendsCardKind.entries - TrendsCardKind.Sleep) {
            assertFalse(kind.name, s.cardFailed(kind))
            assertFalse(kind.name, s.leftOut(kind, unreachable = false))
        }
        assertNotNull(s.steps.dailyAverage)
        assertNotNull(s.steps.change)
        assertFalse(s.sleep.hasData)
        assertNull(s.sleep.durationChange)
        assertFalse(s.sleep.changePending)
        assertTrue(s.insights.none { it is TrendInsight.ShortNights })
    }

    @Test
    fun failedDailySummariesFailTheirCardsAndKeepTheActivities() {
        val s = summary(full.failing(TrendsInput.Days))
        val daysCards = listOf(
            TrendsCardKind.Totals,
            TrendsCardKind.Calendar,
            TrendsCardKind.Steps,
            TrendsCardKind.RestingHr,
            TrendsCardKind.BodyBattery,
            TrendsCardKind.Stress,
        )
        for (kind in daysCards) assertTrue(kind.name, s.cardFailed(kind))
        assertFalse(s.cardFailed(TrendsCardKind.Sleep))
        assertFalse(s.cardFailed(TrendsCardKind.Hrv))
        assertFalse(s.failed.any(TrendsInput.Activities))
        assertEquals(3, s.activities.count)
        assertNull(s.intensity.total)
        assertTrue(s.hasTotalsTiles)
    }

    @Test
    fun failedActivitiesAloneFailNoWholeCard() {
        val s = summary(full.failing(TrendsInput.Activities))
        assertTrue(s.failed.any(TrendsInput.Activities))
        assertFalse(s.cardFailed(TrendsCardKind.Totals))
        assertFalse(s.cardFailed(TrendsCardKind.Calendar))
        assertTrue(s.hasTotalsTiles)
        assertNull(s.activities.timeChange)
        // Under an offline hint card even these cards have only a failure to add.
        assertTrue(s.leftOut(TrendsCardKind.Totals, unreachable = true))
    }

    @Test
    fun aFailedCardBelowTheFoldSaysSoOnAPartlyLoadedPeriod() {
        val s = summary(full.failing(TrendsInput.Weight))
        assertFalse(s.isEmpty)
        assertTrue(s.showsFailure(TrendsInput.Weight, unreachable = false))
        assertFalse(s.showsFailure(TrendsInput.MaxMetrics, unreachable = false))
    }

    @Test
    fun noIntensityInsightIsReadFromFailedDays() {
        val running = TrendsSamples.parts(TrendsPeriod.Week, TrendsSamples.runningWeek)
        assertTrue(summary(running).insights.any { it is TrendInsight.IntensityGoalReached })
        val s = summary(running.failing(TrendsInput.Days))
        assertTrue(
            s.insights.none {
                it is TrendInsight.IntensityGoalReached || it is TrendInsight.IntensityToGo
            },
        )
    }

    @Test
    fun noChangeLineComparesWithAFailedComparisonPart() {
        val loaded = summary(full)
        assertNotNull(loaded.steps.change)
        assertNotNull(loaded.activities.timeChange)
        assertNotNull(loaded.vo2max?.change)
        assertTrue(loaded.insights.any { it is TrendInsight.Vo2MaxUp })

        val s = summary(
            full.failing(
                TrendsInput.PreviousDays,
                TrendsInput.PreviousSleep,
                TrendsInput.PreviousHrv,
                TrendsInput.PreviousActivities,
                TrendsInput.PreviousMaxMetrics,
            ),
        )
        assertNotNull(s.steps.dailyAverage)
        val changes = listOf(
            s.steps.change,
            s.distance.change,
            s.activeKcal.change,
            s.intensity.change,
            s.restingHr.change,
            s.stress.change,
            s.bodyBattery.change,
            s.sleep.durationChange,
            s.sleep.scoreChange,
            s.hrv.change,
            s.activities.timeChange,
            s.vo2max?.change,
        )
        changes.forEachIndexed { i, change -> assertNull("change $i", change) }
        val pending = listOf(
            s.steps.changePending,
            s.distance.changePending,
            s.activeKcal.changePending,
            s.intensity.changePending,
            s.restingHr.changePending,
            s.stress.changePending,
            s.bodyBattery.changePending,
            s.sleep.changePending,
            s.hrv.changePending,
            s.activities.changePending,
        )
        pending.forEachIndexed { i, waiting -> assertFalse("pending $i", waiting) }
        assertNotNull(s.vo2max)
        assertTrue(s.insights.none { it is TrendInsight.Vo2MaxUp })
        // The baseline loaded, so "your usual" still compares.
        assertNotNull(s.steps.changeVsBaseline)
    }

    @Test
    fun aComparisonPartStillLoadingKeepsTheChangeLinesPlace() {
        val s = summary(TrendsSamples.run { full.without(TrendsInput.PreviousDays) })
        assertNull(s.steps.change)
        assertTrue(s.steps.changePending)
    }

    @Test
    fun vo2MaxComparesWithinThePeriodOnlyWhenThePreviousOneIsKnown() {
        fun vo2(day: Int, value: Double) = MaxMetDay(
            MaxMetValue(
                calendarDate = "${week.start.plusDays(day.toLong())}",
                vo2MaxPreciseValue = value,
            ),
        )
        val points = listOf(vo2(0, 48.0), vo2(3, 50.0))
        val known = TrendsAggregator.vo2MaxStats(week.days(), points, previous = emptyList())
        assertEquals(2.0, known!!.change!!.delta, 1e-9)
        assertNull(TrendsAggregator.vo2MaxStats(week.days(), points, previous = null)!!.change)
    }

    @Test
    fun anUncachedPageShowsEachCardsOwnSkeleton() {
        val pages = listOf(
            TrendsPeriod.Week to TrendsSamples.closedWeek,
            TrendsPeriod.Month to TrendsSamples.closedMonth,
        )
        for ((period, range) in pages) {
            val s = TrendsAggregator.loading(period, range, TrendsSamples.today)
            assertEquals(range.days(), s.days)
            assertTrue(s.insightsPending)
            assertFalse(s.failed.any)
            for (kind in TrendsCardKind.entries) assertTrue(kind.name, s.showsSkeleton(kind))
        }
    }
}
