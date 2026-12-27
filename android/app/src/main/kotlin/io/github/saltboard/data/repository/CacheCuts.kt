// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.cache.CacheLeftovers
import java.time.LocalDate

/**
 * What the cache janitor may drop ([io.github.saltboard.data.cache.CacheJanitor]): the cuts of
 * earlier days of the ranges that end today. While today is inside a 28-day block, the block's
 * settled part grows by a day and the live tail moves every day, so yesterday's keys
 * (`summary/range/<block start>/<3 days ago>`, `summary/range/<2 days ago>/<yesterday>`, ...) are
 * orphaned once today's are written. Keys of today's requests are never listed, so pruning costs no
 * request.
 */
object CacheCuts {
    /** How many 28-day blocks, the current one included, are looked at. */
    private const val LOOKBACK_BUCKETS = 3

    /** The leftovers on [today], one entry per kind of range. */
    fun leftovers(today: LocalDate): List<CacheLeftovers> {
        val cuts = rangeCuts(today)
        return DefaultGarminRepository.RANGED_NAMES.map { name ->
            fun keys(ranges: Collection<DateRange>) = ranges.map { key(name, it) }
            CacheLeftovers(keys(cuts.gone), keys(cuts.earlier), keys(cuts.today))
        } + listOf(
            pageCuts(
                today,
                WeighInSearch.leftoverKeys(today, DefaultGarminRepository.WEIGHT_BLOCK),
            ) { day ->
                WeighInSearch
                    .blocks(WeighInSearch.settledEnd(day), WeighInSearch.lookBackStart(day), day)
                    .map { key(DefaultGarminRepository.WEIGHT_BLOCK, it) }
            },
            pageCuts(
                today,
                SummaryPages.leftoverKeys(today, DefaultGarminRepository.SUMMARY_PAGE),
            ) { day ->
                SummaryPages.of(day).map { key(DefaultGarminRepository.SUMMARY_PAGE, it) }
            },
        )
    }

    private fun key(name: String, range: DateRange): String =
        "$name/${range.start}/${range.endInclusive}"

    private class RangeCuts(
        val gone: Set<DateRange>,
        val earlier: Set<DateRange>,
        val today: List<DateRange>,
    )

    /**
     * Every key the last [LOOKBACK_BUCKETS] blocks can have had (a block's start to each day, each
     * two-day tail and each single day) minus those of [today]'s requests; [RangeCuts.earlier] are
     * the ones the last [EARLIER_CUT_DAYS] days asked for.
     */
    private fun rangeCuts(today: LocalDate): RangeCuts {
        val bucketDays = DefaultGarminRepository.BUCKET_DAYS
        val current = DateRange.day(today).alignedChunks(bucketDays).single()
        val dead = mutableSetOf<DateRange>()
        for (back in 0 until LOOKBACK_BUCKETS) {
            val start = current.start.minusDays(back.toLong() * bucketDays)
            val block = DateRange(start, minOf(start.plusDays(bucketDays - 1L), today))
            block.days().forEach { day ->
                dead += DateRange(start, day)
                dead += DateRange.day(day)
                if (day.isAfter(start)) dead += DateRange(day.minusDays(1), day)
            }
            dead -= requestsOn(today, block).toSet()
        }
        // The blocks that any of these days can lie in.
        val blocks = current.start.minusDays(bucketDays.toLong())
        val earlier = (1L..EARLIER_CUT_DAYS).flatMap { back ->
            val day = today.minusDays(back)
            requestsOn(day, DateRange(blocks, day))
        }.toSet().intersect(dead)
        // The day before the first of them belongs to its live tail.
        val replaced = DateRange(today.minusDays(EARLIER_CUT_DAYS + 1), today)
        return RangeCuts(dead - earlier, earlier, requestsOn(today, replaced))
    }

    private fun requestsOn(day: LocalDate, range: DateRange): List<DateRange> =
        DefaultGarminRepository.requestRanges(range, DefaultGarminRepository.BUCKET_DAYS, day)

    /**
     * The [leftovers] of long pages that get a new cut every few weeks: [pagesOn] are the keys a
     * day asks for, newest first. Only the two newest pages can change from one day to the next.
     */
    private fun pageCuts(
        today: LocalDate,
        leftovers: List<String>,
        pagesOn: (LocalDate) -> List<String>,
    ): CacheLeftovers {
        val before = pagesOn(today.minusDays(EARLIER_CUT_DAYS)).toSet()
        val (earlier, gone) = leftovers.partition { it in before }
        return CacheLeftovers(gone, earlier, pagesOn(today).take(2) - before)
    }
}
