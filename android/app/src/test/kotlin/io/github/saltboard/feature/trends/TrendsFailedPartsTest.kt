// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.feature.trends.TrendsSamples.failing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A part that failed with nothing cached is unknown, not empty (#144): its cards show their own
 * failure, never 0 or "no readings", and nothing compares with a failed comparison part. Synthetic pages of [TrendsSamples].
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
        for (input in TrendsInput.own) assertFalse(input.name, s.showsSkeleton(input))
        // The hint card says it once: no card adds a failure of its own.
        for (card in TrendsCard.entries) assertFalse(card.name, s.shows(card, unreachable = true))
        assertNull(s.steps.change)
        assertFalse(s.steps.changePending)
        assertNull(s.changes)
        assertFalse(s.changesPending)
        assertNull(s.weight)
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
        for (input in TrendsInput.own) assertTrue(input.name, s.showsSkeleton(input))
        // The failed weigh-ins wait for the hint too.
        assertFalse(s.shows(TrendsCard.Weight, unreachable = false))
    }

    @Test
    fun oneFailedPartFailsOnlyItsOwnCard() {
        val s = summary(full.failing(TrendsInput.Sleep))
        assertFalse(s.isEmpty)
        assertNull(hint(s))
        assertEquals(listOf(TrendsInput.Sleep), s.failed.inputs)
        assertFalse(s.showsSkeleton(TrendsInput.Sleep))
        for (card in TrendsCard.entries) assertTrue(card.name, s.shows(card, unreachable = false))
        assertNotNull(s.steps.headline)
        assertNotNull(s.steps.change)
        assertFalse(s.sleep.hasData)
        assertNull(s.sleep.lastNights)
        // The other metrics are still compared; the nights are not.
        assertTrue(s.changes!!.rows.isNotEmpty())
        assertTrue(s.changes!!.rows.none { it.kind == ComparedKind.Sleep })
    }

    @Test
    fun failedDailySummariesKeepTheActivities() {
        val s = summary(full.failing(TrendsInput.Days))
        assertTrue(s.failed.any(TrendsInput.Days))
        assertFalse(s.failed.any(TrendsInput.Activities))
        assertEquals(3, s.activities.count)
        assertNull(s.intensity.total)
        assertNull(s.steps.headline)
    }

    @Test
    fun aFailedWeighInSaysSoOnAPartlyLoadedPeriod() {
        val s = summary(full.failing(TrendsInput.Weight))
        assertFalse(s.isEmpty)
        assertNull(s.weight)
        assertTrue(s.shows(TrendsCard.Weight, unreachable = false))
    }

    @Test
    fun nothingComparesWithAFailedPeriodBefore() {
        assertNotNull(summary(full).changes)
        val s = summary(
            full.failing(
                TrendsInput.PreviousDays,
                TrendsInput.PreviousSleep,
                TrendsInput.PreviousHrv,
                TrendsInput.PreviousActivities,
            ),
        )
        assertNotNull(s.steps.headline)
        assertNull(s.steps.change)
        assertFalse(s.steps.changePending)
        assertNull(s.changes)
        assertFalse(s.changesPending)
        assertFalse(s.shows(TrendsCard.Compared, unreachable = false))
        // The baseline loaded, so "your usual" still compares.
        assertNotNull(s.restingHr.againstUsual)
    }

    /** "Much like the week before" speaks of everything, so it needs everything. */
    @Test
    fun nothingChangedIsNotSaidOfAPeriodThatIsPartlyUnknown() {
        // Sleep and HRV are about the same; the steps and the rest are unknown.
        val s = summary(full.failing(TrendsInput.PreviousDays, TrendsInput.PreviousActivities))
        assertNull(s.changes)
        assertFalse(s.shows(TrendsCard.Compared, unreachable = false))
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
            assertFalse(s.failed.any)
            for (input in TrendsInput.own) assertTrue(input.name, s.showsSkeleton(input))
            // Every card has its place, but the weigh-in: most periods have none.
            for (card in TrendsCard.entries - TrendsCard.Weight) {
                assertTrue(card.name, s.shows(card, unreachable = false))
            }
            assertFalse(s.shows(TrendsCard.Weight, unreachable = false))
        }
    }
}
