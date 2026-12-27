// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruning the per-day leftovers of the current 28-day block ([CacheCuts]): yesterday's range keys
 * that today's requests no longer use are listed, and no key of today's requests ever is (pruning
 * must never cost a request). What the last days have left goes only once today's keys are stored.
 */
class LeftoverKeysTest {
    private val bucket = DefaultGarminRepository.BUCKET_DAYS

    /**
     * Week, month, Today's 28-day context, a single day and a year, as the screens ask for them.
     */
    private fun screenRanges(today: LocalDate): List<DateRange> = listOf(
        DateRange.isoWeek(today),
        DateRange.isoWeek(today.minusWeeks(1)),
        DateRange.month(today),
        DateRange.month(today.minusMonths(1)),
        DateRange.lastDays(today, 28),
        DateRange.lastDays(today, 365),
        DateRange.day(today),
        DateRange.day(today.minusDays(1)),
        DateRange.day(today.minusDays(5)),
    )

    private fun keysUsed(today: LocalDate): Set<String> = screenRanges(today).flatMap { range ->
        val clipped = range.clipTo(today) ?: return@flatMap emptyList()
        DefaultGarminRepository.requestRanges(clipped, bucket, today).flatMap { part ->
            DefaultGarminRepository.RANGED_NAMES.map { "$it/${part.start}/${part.endInclusive}" }
        }
    }.toSet()

    /** Every day of two whole blocks, so every position of today inside a block is covered. */
    private val days = (0L until 2L * bucket).map { LocalDate.parse("2026-10-01").plusDays(it) }

    /** Everything the janitor drops once today's keys are stored. */
    private fun leftoverKeys(today: LocalDate): Set<String> =
        CacheCuts.leftovers(today).flatMap { it.gone + it.earlierCuts }.toSet()

    @Test
    fun keysInUseTodayAreNeverLeftovers() {
        days.forEach { today ->
            val leftovers = leftoverKeys(today)
            val clash = keysUsed(today).intersect(leftovers)
            assertTrue("$today: $clash", clash.isEmpty())
        }
    }

    @Test
    fun yesterdaysKeysThatTodayDoesNotUseArePruned() {
        days.forEach { today ->
            val leftovers = leftoverKeys(today)
            val orphaned = keysUsed(today.minusDays(1)) - keysUsed(today)
            // Only keys inside the blocks the janitor looks at (current + 2 before) can be listed.
            val oldest = DateRange.day(today).alignedChunks(bucket).single().start
                .minusDays(2L * bucket)
            val inScope = orphaned.filter { key ->
                !LocalDate.parse(key.split('/')[2]).isBefore(oldest)
            }
            val missing = inScope.filterNot { it in leftovers }
            assertTrue("$today: $missing", missing.isEmpty())
        }
    }

    @Test
    fun aDayInsideTheBlockListsTheSettledPartAndTheTailOfTheDayBefore() {
        // Block 19 Nov – 16 Dec. On 3 Dec the requests are 19 Nov – 1 Dec and 2–3 Dec; on 2 Dec
        // they were 19–30 Nov and 1–2 Dec.
        val leftovers = leftoverKeys(LocalDate.parse("2026-12-03"))
        assertTrue("summary/range/2026-11-19/2026-11-30" in leftovers)
        assertTrue("summary/range/2026-12-01/2026-12-02" in leftovers)
        assertTrue("summary/range/2026-11-19/2026-12-01" !in leftovers)
        assertTrue("summary/range/2026-12-02/2026-12-03" !in leftovers)
        // Every bucketed endpoint gets the same treatment; the weigh-in search's earlier block
        // cuts and those of the own months are listed too (WeighInSearchTest, SummaryPagesTest).
        val perName = leftovers.groupBy { it.substringBeforeLast('/').substringBeforeLast('/') }
        assertEquals(
            DefaultGarminRepository.RANGED_NAMES.toSet() + DefaultGarminRepository.WEIGHT_BLOCK +
                DefaultGarminRepository.SUMMARY_PAGE,
            perName.keys,
        )
    }

    /**
     * What a screen of one of the last seven days asked for waits for today's; older cuts do not.
     */
    @Test
    fun theCutsOfTheLastDaysWaitForTodays() {
        days.forEach { today ->
            val leftovers = CacheCuts.leftovers(today)
            val gone = leftovers.flatMap { it.gone }.toSet()
            val todays = leftovers.flatMap { it.todaysCut }.toSet()
            for (back in 1L..EARLIER_CUT_DAYS) {
                val used = keysUsed(today.minusDays(back))
                assertEquals("$today, $back days back", emptySet<String>(), used.intersect(gone))
            }
            val ranges = leftovers.first { it.gone.any { key -> key.startsWith("summary/range") } }
            assertTrue("$today", ranges.earlierCuts.isNotEmpty())
            // Together they are what a week asks for: nothing is dropped that has no successor.
            val week = DateRange.lastDays(today, 7)
            val requests = DefaultGarminRepository.requestRanges(week, bucket, today)
                .map { "summary/range/${it.start}/${it.endInclusive}" }
            assertTrue("$today", todays.containsAll(requests))
        }
        val gone = CacheCuts.leftovers(LocalDate.parse("2026-12-03")).flatMap { it.gone }
        assertTrue("summary/range/2026-11-19/2026-11-22" in gone)
    }
}
