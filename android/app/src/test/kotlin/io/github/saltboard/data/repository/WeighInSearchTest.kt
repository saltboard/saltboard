// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [WeighInSearch]: aligned blocks, newest first, covering five full years in at most six, stopping
 * at the first hit or failure.
 */
class WeighInSearchTest {
    private val today = LocalDate.parse("2026-12-05")

    private fun weighIn(day: LocalDate, kg: Double) = WeightEntry(
        calendarDate = day.toString(),
        date = day.atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg * 1000,
    )

    /** Counts block requests; the block with [rateLimitedCall] (1-based) answers 429. */
    private class CountingRepo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        val blocks = mutableListOf<DateRange>()
        var rateLimitedCall: Int? = null

        override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
            blocks += block
            if (blocks.size == rateLimitedCall) throw GarminException.RateLimited(30)
            return fake.weighInBlock(block, refresh)
        }
    }

    private val cover = WeighInSearch.lookBackStart(today)

    @Test
    fun blocksAreAlignedNewestFirstAndBounded() {
        val end = WeighInSearch.endBefore(today.minusDays(119))
        // The day before the 28-day bucket that holds the shown day.
        assertEquals(0L, end.plusDays(1).toEpochDay() % 28)
        assertTrue(!end.isAfter(today.minusDays(119)))
        val blocks = WeighInSearch.blocks(end, cover, today)
        assertTrue(blocks.size <= WeighInSearch.MAX_BLOCKS)
        assertTrue(!blocks.last().start.isAfter(cover))
        assertTrue(end in blocks.first())
        blocks.forEach { block ->
            assertEquals(0L, block.start.toEpochDay() % WeighInSearch.BLOCK_DAYS)
            assertTrue(block.dayCount <= WeighInSearch.BLOCK_DAYS)
            assertTrue(!block.endInclusive.isAfter(WeighInSearch.settledEnd(today)))
        }
        // Contiguous, no gap and no overlap.
        blocks.zipWithNext().forEach { (newer, older) ->
            assertEquals(newer.start.minusDays(1), older.endInclusive)
        }
    }

    @Test
    fun theNewestBlockStopsBeforeTodaysBucket() {
        val cut = WeighInSearch.settledEnd(today)
        // The day before the 28-day bucket that holds today: never a live day.
        assertEquals(0L, cut.plusDays(1).toEpochDay() % 28)
        assertTrue(cut.isBefore(today))
        assertTrue(today.toEpochDay() - cut.toEpochDay() <= 28)
        val newest = WeighInSearch.blocks(cut, cover, today).first()
        assertEquals(cut, newest.endInclusive)
    }

    @Test
    fun anEndPastTheCutIsSearchedUpToTheCut() = runBlocking {
        val repo = CountingRepo()
        val cut = WeighInSearch.settledEnd(today)
        repo.fake.weights = listOf(weighIn(cut, 80.0), weighIn(cut.plusDays(1), 79.0))
        val found = WeighInSearch(repo).latestUpTo(today, cover, today)
        assertEquals(WeighInLookup.Found(weighIn(cut, 80.0)), found)
        assertTrue(repo.blocks.all { !it.endInclusive.isAfter(cut) })
    }

    @Test
    fun theSearchCoversFiveFullYearsWithAtMostSixRequestsOnEveryDay() {
        // "No weigh-ins in the last 5 years" must be true whatever today is: every day of eight
        // years, searched on that day and a year later.
        var day = LocalDate.parse("2020-01-01")
        while (day.isBefore(LocalDate.parse("2028-01-01"))) {
            for (on in listOf(day, day.plusYears(1))) {
                val end = WeighInSearch.endBefore(day)
                val blocks = WeighInSearch.blocks(end, WeighInSearch.lookBackStart(day), on)
                val oldest = blocks.last().start
                assertTrue("$day $on: $oldest", !oldest.isAfter(day.minusYears(5)))
                assertTrue("$day $on: ${blocks.size}", blocks.size <= 6)
            }
            day = day.plusDays(1)
        }
    }

    @Test
    fun everySearchOfADayReadsTheSameBlocks() {
        // Today's card and the Weight detail on any shown day ask for the same block keys on the
        // same day, whatever the search's end: one search fills the cache for the others.
        val cut = WeighInSearch.settledEnd(today)
        val blocks = (0L..400L).map { today.minusDays(it) }
            .flatMap { WeighInSearch.blocks(WeighInSearch.endBefore(it), cover, today) }
            .toSet()
        blocks.forEach { assertEquals(WeighInSearch.alignedBlock(it.start, cut), it) }
        // One key per aligned block, never one per search end.
        assertEquals(blocks.map { it.start }.toSet().size, blocks.size)
    }

    @Test
    fun theCutsTheSearchNoLongerUsesAreCacheLeftovers() {
        // Every day of two whole blocks, so the cut moves through every bucket of a block.
        val days = (0L until 2L * WeighInSearch.BLOCK_DAYS)
            .map { LocalDate.parse("2026-01-01").plusDays(it) }

        // Today's card on the day and on shown days up to 400 days back.
        fun keysUsed(on: LocalDate): Set<String> = (0L..400L step 9).map { on.minusDays(it) }
            .flatMap { shown ->
                WeighInSearch.blocks(
                    WeighInSearch.endBefore(shown),
                    WeighInSearch.lookBackStart(shown),
                    on,
                )
            }
            .map { "p/${it.start}/${it.endInclusive}" }
            .toSet()
        days.forEach { day ->
            val leftovers = WeighInSearch.leftoverKeys(day, "p").toSet()
            val used = keysUsed(day)
            assertTrue("$day: ${used.intersect(leftovers)}", used.intersect(leftovers).isEmpty())
            // Yesterday's cut of a block, when the cut moved on today (a whole block stays).
            val orphaned = (keysUsed(day.minusDays(1)) - used).filter { key ->
                val (start, end) = key.split('/').drop(1).map(LocalDate::parse)
                end != start.plusDays(WeighInSearch.BLOCK_DAYS - 1L)
            }
            assertTrue("$day: ${orphaned - leftovers}", leftovers.containsAll(orphaned))
        }
    }

    @Test
    fun stopsAtTheFirstBlockWithAWeighInAndTakesItsNewest() = runBlocking {
        val repo = CountingRepo()
        val end = WeighInSearch.endBefore(today.minusDays(119))
        val third = WeighInSearch.blocks(end, cover, today)[2]
        val older = weighIn(third.start.plusDays(10), 82.0)
        val newest = weighIn(third.start.plusDays(200), 81.0)
        // One even older, in the fourth block: never asked for.
        repo.fake.weights = listOf(weighIn(third.start.minusDays(30), 83.0), older, newest)
        val result = WeighInSearch(repo).latestUpTo(end, cover, today)
        assertEquals(WeighInLookup.Found(newest), result)
        assertEquals(3, repo.blocks.size)
    }

    @Test
    fun a429StopsTheSearchAtOnce() = runBlocking {
        val repo = CountingRepo()
        repo.rateLimitedCall = 2
        repo.fake.weights = listOf(weighIn(LocalDate.parse("2020-06-01"), 80.0))
        val result = WeighInSearch(repo).latestUpTo(WeighInSearch.endBefore(today), cover, today)
        assertTrue(result is WeighInLookup.Failed)
        assertTrue((result as WeighInLookup.Failed).error is GarminException.RateLimited)
        assertEquals(2, repo.blocks.size)
    }

    @Test
    fun noneInTheLookBack() = runBlocking {
        val repo = CountingRepo()
        val end = WeighInSearch.endBefore(today)
        val result = WeighInSearch(repo).latestUpTo(end, cover, today)
        assertEquals(WeighInLookup.None, result)
        assertEquals(WeighInSearch.blocks(end, cover, today), repo.blocks)
    }
}
