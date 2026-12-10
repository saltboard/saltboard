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
     * Every block answered and none has a weigh-in: there is none from [since] to the searched end.
     * Older weigh-ins are not searched (bounded look-back), so this is not "never weighed".
     */
    data class NoneSince(val since: LocalDate) : WeighInLookup

    /** A block failed (a 429 stops the search at once); blocks answered before stay cached. */
    data class Failed(val error: GarminException) : WeighInLookup
}

/**
 * The backwards search for the latest weigh-in of any age (docs/ux-snapshot-tab.md §1.2 Weight,
 * #46). Garmin's `previousDateWeight` looks back only about 31 days, so a weigh-in older than the
 * loaded days plus those 31 days is found here: aligned blocks of [BLOCK_DAYS] days (one request
 * each, [GarminRepository.weighInBlock]), newest first, at most [MAX_BLOCKS], stopping at the first
 * block with a weigh-in. Block starts are epoch-aligned like the 28-day buckets, so a settled block
 * keeps its cache key and is fetched once ever.
 */
class WeighInSearch(private val repository: GarminRepository) {
    /**
     * The latest weigh-in on or before [end], searched block by block, or why there is none. Any
     * failure ends the search ([WeighInLookup.Failed]); a 429 is never retried here. Blocks that
     * start before [notBefore] are left out (prefetch's history limit).
     */
    suspend fun latestUpTo(
        end: LocalDate,
        refresh: Boolean = false,
        notBefore: LocalDate? = null,
    ): WeighInLookup {
        var since = end.plusDays(1)
        val searched = blocks(end).takeWhile { notBefore == null || !it.start.isBefore(notBefore) }
        for (block in searched) {
            val entries = try {
                repository.weighInBlock(block, refresh)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GarminException) {
                return WeighInLookup.Failed(e)
            }
            LatestWeighIn.of(entries, block.endInclusive)?.let { return WeighInLookup.Found(it) }
            since = block.start
        }
        return WeighInLookup.NoneSince(since)
    }

    companion object {
        /** Days per block: 13 × 28, inside Garmin's 365-day limit and on 28-day bucket starts. */
        const val BLOCK_DAYS = 364

        /** Blocks searched at most (about five years back). */
        const val MAX_BLOCKS = 5

        /**
         * The blocks up to [end], newest first: epoch-aligned [BLOCK_DAYS]-day blocks, the newest
         * cut at [end].
         */
        fun blocks(end: LocalDate, maxBlocks: Int = MAX_BLOCKS): List<DateRange> {
            val blocks = mutableListOf<DateRange>()
            var last = end
            repeat(maxBlocks) {
                val index = Math.floorDiv(last.toEpochDay(), BLOCK_DAYS.toLong())
                val start = LocalDate.ofEpochDay(index * BLOCK_DAYS)
                blocks += DateRange(start, last)
                last = start.minusDays(1)
            }
            return blocks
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
    }
}
