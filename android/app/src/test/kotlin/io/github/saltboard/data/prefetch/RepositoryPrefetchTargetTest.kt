// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.MeHistoryPart
import io.github.saltboard.data.repository.PeriodCalls
import io.github.saltboard.data.repository.PeriodKind
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.data.repository.SummaryPages
import io.github.saltboard.data.repository.loadPart
import io.github.saltboard.feature.today.Baselines
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prefetch asks for exactly what the screens load (regression: the fitness age and baseline
 * must be prefetched too, or a swipe shows a skeleton): after the parts of an item ran, the screen's own calls
 * are all answered from the cache, and prefetch sent no request the screen would not send.
 */
class RepositoryPrefetchTargetTest {
    private val today = LocalDate.parse("2026-12-03")

    @Test
    fun prefetchedDayIsCompleteInTheCache() = runTest {
        val repo = FakeGarminRepository()
        val day = LocalDate.parse("2026-11-20")
        val parts =
            RepositoryPrefetchTarget(repo, FakeClock({ today })).parts(PrefetchItem.Day(day))
        parts.forEach { it.fetch() }
        // Today reads every DayCalls part on its own (and needs the 28-day context).
        val shown = repo.cachedOnly { DayCalls.all.map { it.load(repo, day) } }
        assertNotNull("misses: ${repo.misses}", shown)
        assertTrue(repo.misses.isEmpty())
        // Nothing more either: prefetch asks for exactly the keys the screen asks for.
        val screen = FakeGarminRepository()
        DayCalls.all.forEach { it.load(screen, day) }
        assertEquals(screen.network.toSet(), repo.network.toSet())
    }

    /**
     * A metric detail's day part is one request, under the same key as Today's part of the day,
     * so the queue never holds the same request twice.
     */
    @Test
    fun aDayPartIsOneRequestKeyedLikeTodaysPart() = runTest {
        val repo = FakeGarminRepository()
        val day = LocalDate.parse("2026-11-20")
        val target = RepositoryPrefetchTarget(repo, FakeClock({ today }))
        val parts = target.parts(PrefetchItem.DayPart(day, DayCalls.hrv))
        assertEquals(listOf("day/$day/hrv"), parts.map { it.key })
        assertTrue(parts.single().key in target.parts(PrefetchItem.Day(day)).map { it.key })
        parts.single().fetch()
        assertNotNull(repo.cachedOnly { DayCalls.hrv.load(repo, day) ?: true })
        assertEquals(listOf("hrv/$day"), repo.network)
    }

    @Test
    fun prefetchedPeriodIsCompleteInTheCache() = runTest {
        val repo = FakeGarminRepository()
        val week = DateRange.isoWeek(LocalDate.parse("2026-11-18"))
        val previous = PrefetchPlanner.shift(week, PeriodKind.Week, -1)
        val item = PrefetchItem.Period(week, previous)
        RepositoryPrefetchTarget(repo, FakeClock({ today })).parts(item).forEach { it.fetch() }
        // Trends reads every PeriodCalls part on its own: the period's and its comparison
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
        // Nothing more either: prefetch asks for exactly the keys the screen asks for.
        val screen = FakeGarminRepository()
        PeriodCalls.own.forEach { it.load(screen, week, today) }
        PeriodCalls.own.forEach { it.load(screen, previous, today) }
        PeriodCalls.context.forEach { it.load(screen, week, today) }
        assertEquals(screen.network.toSet(), repo.network.toSet())
    }

    /** The prefetch keys of a period: one per PeriodCalls part, its comparison period too. */
    @Test
    fun periodPartsAreKeyedByRangeAndName() {
        val week = DateRange.isoWeek(LocalDate.parse("2026-11-18"))
        val previous = PrefetchPlanner.shift(week, PeriodKind.Week, -1)
        val keys = RepositoryPrefetchTarget(FakeGarminRepository(), FakeClock({ today }))
            .parts(PrefetchItem.Period(week, previous))
            .map { it.key }
        val own = listOf("days", "sleep", "hrv", "activities", "maxmet", "weight")
        val expected = own.map { "period/$week/$it" } + own.map { "period/$previous/$it" } +
            listOf("period/$week/baseline", "period/$week/fitnessage")
        assertEquals(expected, keys)
    }

    /** One request per block, under the cache key that Me and the VO2max detail read. */
    @Test
    fun theYearsOfVo2MaxAreOneRequestABlock() = runTest {
        val repo = FakeGarminRepository()
        val day = Vo2Blocks.startOf(today)
        val blocks = Vo2Blocks.between(day.minusDays(84), day)
        val parts = RepositoryPrefetchTarget(repo, FakeClock({ today }))
            .parts(PrefetchItem.Vo2Years(blocks))
        assertEquals(blocks.map { "vo2/$it" }, parts.map { it.key })
        parts.forEach { it.fetch() }
        assertEquals(blocks.map { "maxmet/$it" }, repo.network)
    }

    /** The past of Me: exactly the keys its loader asks for, each once. */
    @Test
    fun thePastOfMeIsOneRequestAPageAndAWeek() = runTest {
        suspend fun requests(part: MeHistoryPart): List<String> {
            val repo = FakeGarminRepository()
            RepositoryPrefetchTarget(repo, FakeClock({ today }))
                .parts(PrefetchItem.MeHistory(part, today)).forEach { it.fetch() }
            return repo.network
        }
        val before = ScreenRequests.comparedBefore(today)
        assertEquals(
            listOf("summaries/$before", "sleeps/$before"),
            requests(MeHistoryPart.Compared),
        )
        assertEquals(SummaryPages.of(today).map { "page/$it" }, requests(MeHistoryPart.Months))
        val weeks = requests(MeHistoryPart.FitnessAges)
        assertEquals(FitnessMath.comparedSampleDates(today).map { "fitnessage/$it" }, weeks)
        assertTrue("${weeks.size}", weeks.size in 25..26)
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
}
