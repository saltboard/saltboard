// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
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
 * The backwards search for the latest weigh-in of any age (docs/ux-snapshot-tab.md §1.2 Weight,
 * #46). Garmin's `previousDateWeight` looks back only about 31 days, so a weigh-in older than the
 * loaded days plus those 31 days is found here: aligned blocks of [BLOCK_DAYS] days (one request
 * each, [GarminRepository.weighInBlock]), newest first, until they cover [LOOK_BACK_YEARS] full
 * years (at most [MAX_BLOCKS]), stopping at the first block with a weigh-in. Block starts are
 * epoch-aligned like the 28-day buckets, so a settled block keeps its cache key and is fetched
 * once ever.
 */
class WeighInSearch(private val repository: GarminRepository) {
    /**
     * The latest weigh-in on or before [end], searched block by block back to [coverFrom]
     * ([lookBackStart]), or why there is none. Any failure ends the search
     * ([WeighInLookup.Failed]); a 429 is never retried here. Blocks that start before [notBefore]
     * are left out (prefetch's history limit). Every block is settled (it ends weeks before today),
     * so it always comes from the cache once fetched, also on a pull-to-refresh: a new weigh-in
     * shows up in the recent days, never in a settled block.
     */
    suspend fun latestUpTo(
        end: LocalDate,
        coverFrom: LocalDate,
        notBefore: LocalDate? = null,
    ): WeighInLookup {
        val searched = blocks(end, coverFrom)
            .takeWhile { notBefore == null || !it.start.isBefore(notBefore) }
        for (block in searched) {
            val entries = try {
                repository.weighInBlock(block)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GarminException) {
                return WeighInLookup.Failed(e)
            }
            LatestWeighIn.of(entries, block.endInclusive)?.let { return WeighInLookup.Found(it) }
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
         * Blocks needed at most to cover [LOOK_BACK_YEARS] years: the newest block is cut at the
         * search's end and can be a day long, so five years can take six blocks.
         */
        const val MAX_BLOCKS = 6

        /** How many past newest-block ends per Snapshot window [leftoverBlockKeys] looks at. */
        const val LEFTOVER_LOOKBACK_BUCKETS = 3

        /** The first day the search must cover on [today]: [LOOK_BACK_YEARS] years back. */
        fun lookBackStart(today: LocalDate): LocalDate = today.minusYears(LOOK_BACK_YEARS.toLong())

        /**
         * The blocks up to [end], newest first: epoch-aligned [BLOCK_DAYS]-day blocks, the newest
         * cut at [end], until the oldest starts on or before [coverFrom] (at most [MAX_BLOCKS]).
         */
        fun blocks(end: LocalDate, coverFrom: LocalDate): List<DateRange> {
            val blocks = mutableListOf(blockUpTo(end))
            while (blocks.last().start.isAfter(coverFrom) && blocks.size < MAX_BLOCKS) {
                blocks += blockUpTo(blocks.last().start.minusDays(1))
            }
            return blocks
        }

        /** The epoch-aligned block that holds [last], cut at [last]. */
        fun blockUpTo(last: LocalDate): DateRange {
            val index = Math.floorDiv(last.toEpochDay(), BLOCK_DAYS.toLong())
            return DateRange(LocalDate.ofEpochDay(index * BLOCK_DAYS), last)
        }

        /**
         * The last day the search covers for a load whose weight starts on [firstDay]: the day
         * before the 28-day bucket that holds it. [GarminRepository.weightHistory] reads that whole
         * bucket, and its `previousDateWeight` the ~31 days before the bucket, so the search only
         * has to look further back. The day moves once per bucket, so the newest block's key
         * changes every 28 days and the older blocks' never.
         */
        fun endBefore(firstDay: LocalDate): LocalDate {
            val bucket = DefaultGarminRepository.BUCKET_DAYS.toLong()
            return LocalDate.ofEpochDay(Math.floorDiv(firstDay.toEpochDay(), bucket) * bucket)
                .minusDays(1)
        }

        /**
         * Cache keys of the Snapshot searches' newest blocks that moved on: the newest block is
         * cut at [SnapshotRequests.weighInSearchEnd], which moves every 28 days, so the cut block
         * of the [lookbackBuckets] ends before is never asked again (unless it is a whole block,
         * still searched as an older one). Keys in use today are never listed. Weight detail
         * searches end on other days; their files are bounded by the cache's size budget.
         */
        fun leftoverBlockKeys(
            today: LocalDate,
            lookbackBuckets: Int = LEFTOVER_LOOKBACK_BUCKETS,
        ): List<String> {
            fun key(block: DateRange) =
                "${DefaultGarminRepository.WEIGHT_BLOCK}/${block.start}/${block.endInclusive}"
            val bucket = DefaultGarminRepository.BUCKET_DAYS.toLong()
            val ends = SnapshotWindow.entries.map { SnapshotRequests.weighInSearchEnd(it, today) }
            val inUse = ends.map { key(blockUpTo(it)) }.toSet()
            val moved = ends.flatMap { end ->
                (1..lookbackBuckets).map { back -> blockUpTo(end.minusDays(back * bucket)) }
            }
            return moved.filter { it.dayCount < BLOCK_DAYS }
                .map(::key)
                .filter { it !in inUse }
                .distinct()
        }
    }
}
