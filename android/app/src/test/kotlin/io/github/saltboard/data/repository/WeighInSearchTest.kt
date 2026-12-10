// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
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
        // The day before the 28-day bucket that holds the first loaded day.
        assertEquals(0L, end.plusDays(1).toEpochDay() % 28)
        assertTrue(!end.isAfter(today.minusDays(119)))
        val blocks = WeighInSearch.blocks(end, cover)
        assertTrue(blocks.size <= WeighInSearch.MAX_BLOCKS)
        assertTrue(!blocks.last().start.isAfter(cover))
        assertEquals(end, blocks.first().endInclusive)
        blocks.forEach { block ->
            assertEquals(0L, block.start.toEpochDay() % WeighInSearch.BLOCK_DAYS)
            assertTrue(block.dayCount <= WeighInSearch.BLOCK_DAYS)
        }
        // Contiguous, no gap and no overlap.
        blocks.zipWithNext().forEach { (newer, older) ->
            assertEquals(newer.start.minusDays(1), older.endInclusive)
        }
        // Older blocks keep their keys when the end moves on by a bucket.
        val later = WeighInSearch.blocks(end.plusDays(28), cover)
        assertEquals(blocks.drop(1).take(3), later.drop(1).take(3))
    }

    @Test
    fun theSearchCoversFiveFullYearsWithAtMostSixRequestsOnEveryDay() {
        // "No weigh-ins in the last 5 years" must be true whatever today is: every day of eight
        // years, for both windows.
        var day = LocalDate.parse("2020-01-01")
        while (day.isBefore(LocalDate.parse("2028-01-01"))) {
            for (window in SnapshotWindow.entries) {
                val end = SnapshotRequests.weighInSearchEnd(window, day)
                val blocks = WeighInSearch.blocks(end, WeighInSearch.lookBackStart(day))
                val oldest = blocks.last().start
                assertTrue("$window $day: $oldest", !oldest.isAfter(day.minusYears(5)))
                assertTrue("$window $day: ${blocks.size}", blocks.size <= 6)
            }
            day = day.plusDays(1)
        }
    }

    @Test
    fun stopsAtTheFirstBlockWithAWeighInAndTakesItsNewest() = runBlocking {
        val repo = CountingRepo()
        val end = WeighInSearch.endBefore(today.minusDays(119))
        val third = WeighInSearch.blocks(end, cover)[2]
        val older = weighIn(third.start.plusDays(10), 82.0)
        val newest = weighIn(third.start.plusDays(200), 81.0)
        // One even older, in the fourth block: never asked for.
        repo.fake.weights = listOf(weighIn(third.start.minusDays(30), 83.0), older, newest)
        val result = WeighInSearch(repo).latestUpTo(end, cover)
        assertEquals(WeighInLookup.Found(newest), result)
        assertEquals(3, repo.blocks.size)
    }

    @Test
    fun a429StopsTheSearchAtOnce() = runBlocking {
        val repo = CountingRepo()
        repo.rateLimitedCall = 2
        repo.fake.weights = listOf(weighIn(LocalDate.parse("2020-06-01"), 80.0))
        val result = WeighInSearch(repo).latestUpTo(WeighInSearch.endBefore(today), cover)
        assertTrue(result is WeighInLookup.Failed)
        assertTrue((result as WeighInLookup.Failed).error is GarminException.RateLimited)
        assertEquals(2, repo.blocks.size)
    }

    @Test
    fun noneInTheLookBack() = runBlocking {
        val repo = CountingRepo()
        val end = WeighInSearch.endBefore(today)
        val result = WeighInSearch(repo).latestUpTo(end, cover)
        assertEquals(WeighInLookup.None, result)
        assertEquals(WeighInSearch.blocks(end, cover), repo.blocks)
    }
}
