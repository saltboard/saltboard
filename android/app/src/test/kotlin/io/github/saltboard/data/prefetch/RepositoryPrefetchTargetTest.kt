// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PeriodCalls
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.data.repository.SnapshotRequests
import io.github.saltboard.data.repository.WeighInSearch
import io.github.saltboard.data.repository.loadPart
import io.github.saltboard.feature.today.Baselines
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prefetch asks for exactly what the screens load (regression: Week/Month's fitness age and baseline
 * must be prefetched too, or a swipe shows a skeleton): after the parts of an item ran, the screen's own calls
 * are all answered from the cache.
 */
class RepositoryPrefetchTargetTest {
    private val today = LocalDate.parse("2026-12-03")

    @Test
    fun prefetchedDayIsCompleteInTheCache() = runTest {
        val repo = FakeGarminRepository()
        val day = LocalDate.parse("2026-11-20")
        val parts = RepositoryPrefetchTarget(repo) { today }.parts(PrefetchItem.Day(day))
        parts.forEach { it.fetch() }
        // Today reads every DayCalls part on its own (and needs the 28-day context).
        val shown = repo.cachedOnly { DayCalls.all.map { it.load(repo, day) } }
        assertNotNull("misses: ${repo.misses}", shown)
        assertTrue(repo.misses.isEmpty())
    }

    @Test
    fun prefetchedPeriodIsCompleteInTheCache() = runTest {
        val repo = FakeGarminRepository()
        val week = DateRange.isoWeek(LocalDate.parse("2026-11-18"))
        val previous = PrefetchPlanner.shift(week, PeriodKind.Week, -1)
        val item = PrefetchItem.Period(week, previous)
        RepositoryPrefetchTarget(repo) { today }.parts(item).forEach { it.fetch() }
        // Week/Month read every PeriodCalls part on its own: the period's and its comparison
        // period's own parts, the baseline and the fitness age.
        val shown = repo.cachedOnly {
            PeriodCalls.own.forEach { it.load(repo, week, today) }
            PeriodCalls.own.forEach { it.load(repo, previous, today) }
            PeriodCalls.context.forEach { it.load(repo, week, today) }
            // Not null: Garmin's "no fitness age" must not read as a cache miss.
            true
        }
        assertNotNull("misses: ${repo.misses}", shown)
        assertTrue(repo.misses.isEmpty())
    }

    /** The prefetch keys of a period: one per PeriodCalls part, its comparison period too. */
    @Test
    fun periodPartsAreKeyedByRangeAndName() {
        val week = DateRange.isoWeek(LocalDate.parse("2026-11-18"))
        val previous = PrefetchPlanner.shift(week, PeriodKind.Week, -1)
        val keys = RepositoryPrefetchTarget(FakeGarminRepository()) { today }
            .parts(PrefetchItem.Period(week, previous))
            .map { it.key }
        val own = listOf("days", "sleep", "hrv", "activities", "maxmet", "weight")
        val expected = own.map { "period/$week/$it" } + own.map { "period/$previous/$it" } +
            listOf("period/$week/baseline", "period/$week/fitnessage")
        assertEquals(expected, keys)
    }

    @Test
    fun cacheOnlyNeverGoesToTheNetwork() = runTest {
        val repo = FakeGarminRepository()
        val day = LocalDate.parse("2026-11-20")
        val parts = repo.cachedOnly {
            DayCalls.day.map { call -> loadPart { call.load(repo, day) } }
        }
        assertEquals(null, parts)
        assertTrue(repo.network.isEmpty())
        assertEquals(7, repo.misses.size)
    }

    @Test
    fun screenRangesMatchTheScreens() {
        assertEquals(Baselines.WINDOW_DAYS.toLong(), ScreenRequests.DAY_CONTEXT_DAYS)
        val week = DateRange.isoWeek(LocalDate.parse("2026-11-18"))
        val baseline = ScreenRequests.periodBaseline(week)
        assertEquals(week.start.minusDays(1), baseline.endInclusive)
        assertEquals(TrendMath.BASELINE_DAYS, baseline.dayCount)
        val current = DateRange.isoWeek(today)
        assertEquals(today, ScreenRequests.periodFitnessDate(current, today))
        assertEquals(week.endInclusive, ScreenRequests.periodFitnessDate(week, today))
    }

    // ------------------------------------------------------------ Snapshot Weight card (#46)

    /** Counts the weigh-in search's block calls; [failure] makes every block fail. */
    private class Blocks(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        val asked = mutableListOf<DateRange>()
        var failure: GarminException? = null

        override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
            asked += block
            failure?.let { throw it }
            return fake.weighInBlock(block, refresh)
        }
    }

    private fun weighIn(day: LocalDate) = WeightEntry(
        calendarDate = day.toString(),
        date = day.atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = 80_000.0,
    )

    private fun target(
        repo: GarminRepository,
        showWeight: Boolean = true,
        rules: PrefetchRules = PrefetchRules.App,
    ) = RepositoryPrefetchTarget(repo, showWeight = { showWeight }, rules = rules) { today }

    private suspend fun RepositoryPrefetchTarget.fetchSnapshot() =
        parts(PrefetchItem.Snapshot).forEach { it.fetch() }

    @Test
    fun theWeighInSearchIsPrefetchedOnlyWithinTheHistoryLimitAndOnce() = runTest {
        val repo = Blocks()
        target(repo).fetchSnapshot()
        val oldest = today.minusYears(PrefetchRules.App.historyYears)
        assertTrue(repo.asked.isNotEmpty())
        assertTrue("${repo.asked}", repo.asked.size <= 3)
        assertTrue(repo.asked.all { !it.start.isBefore(oldest) })
        // The Snapshot tab then finds its Weight card in the cache.
        val window = SnapshotWindow.MONTHS
        val shown = repo.cachedOnly {
            repo.weightHistory(SnapshotRequests.firstPaint(window, today))
            WeighInSearch(repo).latestUpTo(
                SnapshotRequests.weighInSearchEnd(window, today),
                coverFrom = WeighInSearch.lookBackStart(today),
                notBefore = oldest,
            )
        }
        assertNotNull("misses: ${repo.fake.misses}", shown)
        // A second run asks Garmin nothing: settled blocks stay cached.
        val before = repo.fake.network.size
        target(repo).fetchSnapshot()
        assertEquals(before, repo.fake.network.size)
        // The prefetcher's own rules bound it: one year, no block older than that.
        val short = Blocks()
        target(short, rules = PrefetchRules(historyYears = 1)).fetchSnapshot()
        assertTrue(short.asked.all { !it.start.isBefore(today.minusYears(1)) })
    }

    @Test
    fun noSearchWithARecentWeighInOrWhenWeightIsHidden() = runTest {
        val recent = Blocks()
        recent.fake.weights = listOf(weighIn(today.minusDays(3)))
        target(recent).fetchSnapshot()
        assertTrue(recent.asked.isEmpty())
        // "Show weight" off: no weight part at all.
        val hidden = Blocks()
        val parts = target(hidden, showWeight = false).parts(PrefetchItem.Snapshot)
        assertTrue(parts.none { "weight" in it.key || "weigh-in" in it.key })
        parts.forEach { it.fetch() }
        assertTrue(hidden.asked.isEmpty())
        assertTrue(hidden.fake.network.none { it.startsWith("weight/") })
    }

    @Test
    fun aFailedSearchStopsPrefetch() = runTest {
        val repo = Blocks()
        repo.failure = GarminException.RateLimited(60)
        val search = target(repo).parts(PrefetchItem.Snapshot).single {
            it.key.endsWith("weigh-in-search")
        }
        val thrown = try {
            search.fetch()
            null
        } catch (e: GarminException) {
            e
        }
        assertTrue(thrown is GarminException.RateLimited)
        assertEquals(1, repo.asked.size)
    }
}
