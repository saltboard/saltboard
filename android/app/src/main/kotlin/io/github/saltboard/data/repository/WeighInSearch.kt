// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.GarminException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

/** What [WeighInSearch] found before a day. */
sealed interface WeighInLookup {
    /** The latest real weigh-in of the searched blocks. */
    data class Found(val weighIn: WeightEntry) : WeighInLookup

    /**
     * Every block answered and none has a weigh-in: none in at least the last
     * [WeighInSearch.LOOK_BACK_YEARS] years. Older weigh-ins are not searched (bounded look-back),
     * so this is not "never weighed".
     */
    data object None : WeighInLookup

    /** A block failed (a 429 stops the search at once); blocks answered before stay cached. */
    data class Failed(val error: GarminException) : WeighInLookup
}

/**
 * The backwards search for the latest weigh-in of any age (docs/ux-metric-detail.md "Weight",
 * #46): the Weight detail hero's and Today's Weight card's (docs/ux-home.md §5.6). Garmin's
 * `previousDateWeight` looks back only about 31 days, so a weigh-in older than the loaded days
 * plus those 31 days is found here: epoch-aligned blocks of [BLOCK_DAYS] days (one request each,
 * [GarminRepository.weighInBlock]), newest first, until they cover [LOOK_BACK_YEARS] full years
 * (at most [MAX_BLOCKS]), stopping at the first block with a weigh-in up to the search's end.
 *
 * A block's request never depends on the search's end: it is the whole aligned block, cut only
 * at [settledEnd] of today, so every search of a day (Today on any shown day, the Weight detail
 * on any range) reads the same blocks and one search fills the cache for the others. Only the
 * newest block's cut moves, once per 28-day bucket; its earlier cuts are cache leftovers
 * ([leftoverKeys]).
 */
class WeighInSearch(private val repository: GarminRepository) {
    /**
     * The latest weigh-in on or before [end], searched block by block back to [coverFrom]
     * ([lookBackStart]) on [today], or why there is none. Any failure ends the search
     * ([WeighInLookup.Failed]); a 429 is never retried here. Every block ends by [settledEnd],
     * so once its last day has settled it comes from the cache, also on a pull-to-refresh: a new
     * weigh-in shows up in the day's own request, which covers the days after the blocks.
     */
    suspend fun latestUpTo(end: LocalDate, coverFrom: LocalDate, today: LocalDate): WeighInLookup {
        val last = minOf(end, settledEnd(today))
        for (block in blocks(last, coverFrom, today)) {
            val entries = try {
                repository.weighInBlock(block)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GarminException) {
                return WeighInLookup.Failed(e)
            }
            LatestWeighIn.of(entries, minOf(block.endInclusive, last))
                ?.let { return WeighInLookup.Found(it) }
        }
        return WeighInLookup.None
    }

    companion object {
        /** Days per block: 13 × 28, inside Garmin's 365-day limit and on 28-day bucket starts. */
        const val BLOCK_DAYS = 364

        /**
         * Full years back from today the search covers when every block answers empty: "No
         * weigh-ins in the last 5 years" is then true.
         */
        const val LOOK_BACK_YEARS = 5

        /**
         * Blocks needed at most to cover [LOOK_BACK_YEARS] years: the search's end can be the
         * first day of its block, so five years can take six blocks.
         */
        const val MAX_BLOCKS = 6

        /** The first day the search must cover on [today]: [LOOK_BACK_YEARS] years back. */
        fun lookBackStart(today: LocalDate): LocalDate = today.minusYears(LOOK_BACK_YEARS.toLong())

        /**
         * The block requests of a search up to [end] on [today], newest first: the epoch-aligned
         * [BLOCK_DAYS]-day blocks from the one that holds [end] back until the oldest starts on
         * or before [coverFrom] (at most [MAX_BLOCKS]), each cut at [settledEnd] when it reaches
         * past it. [end] is on or before [settledEnd].
         */
        fun blocks(end: LocalDate, coverFrom: LocalDate, today: LocalDate): List<DateRange> {
            val cut = settledEnd(today)
            val blocks = mutableListOf(alignedBlock(end, cut))
            while (blocks.last().start.isAfter(coverFrom) && blocks.size < MAX_BLOCKS) {
                blocks += alignedBlock(blocks.last().start.minusDays(1), cut)
            }
            return blocks
        }

        /** The epoch-aligned block that holds [day], cut at [cut] when it reaches past it. */
        fun alignedBlock(day: LocalDate, cut: LocalDate): DateRange {
            val index = Math.floorDiv(day.toEpochDay(), BLOCK_DAYS.toLong())
            val start = LocalDate.ofEpochDay(index * BLOCK_DAYS)
            return DateRange(start, minOf(start.plusDays(BLOCK_DAYS - 1L), cut))
        }

        /**
         * The last day a block holds on [today]: the day before today's 28-day bucket
         * ([endBefore]), so a block keeps one key for 28 days. On the first day of a bucket that
         * day is yesterday, which is still live: the newest block is then read once more after
         * yesterday has settled (CachePolicy), like any range that ends yesterday.
         */
        fun settledEnd(today: LocalDate): LocalDate = endBefore(today)

        /**
         * The cache keys (`[keyPrefix]/start/end`) of the blocks no search asks for again on
         * [today]: the earlier cuts ([settledEnd] moves on every 28 days) of the block that holds
         * today's cut and of the block before it.
         */
        fun leftoverKeys(today: LocalDate, keyPrefix: String): List<String> {
            val cut = settledEnd(today)
            val current = alignedBlock(cut, cut)
            val previous = alignedBlock(current.start.minusDays(1), cut)
            val bucket = DefaultGarminRepository.BUCKET_DAYS.toLong()
            return listOf(current, previous).flatMap { block ->
                (1L until BLOCK_DAYS / bucket)
                    .map { DateRange(block.start, block.start.plusDays(it * bucket - 1)) }
                    .filter { it.endInclusive.isBefore(block.endInclusive) }
            }.map { "$keyPrefix/${it.start}/${it.endInclusive}" }
        }

        /**
         * The last day the search covers for [day]: the day before the 28-day bucket that holds
         * it. The weight request of the day ([GarminRepository.weightHistory]) reads that bucket
         * up to the day, and its `previousDateWeight` the ~31 days before it, so the search only
         * has to look further back. Today's Weight card and the Weight detail both search from
         * here for the shown day, so they ask for the same blocks.
         */
        fun endBefore(day: LocalDate): LocalDate {
            val bucket = DefaultGarminRepository.BUCKET_DAYS.toLong()
            return LocalDate.ofEpochDay(Math.floorDiv(day.toEpochDay(), bucket) * bucket)
                .minusDays(1)
        }
    }
}
