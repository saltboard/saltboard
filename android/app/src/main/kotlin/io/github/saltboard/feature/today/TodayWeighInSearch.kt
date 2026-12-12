// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.LatestWeighIn
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.WeighInLookup
import io.github.saltboard.data.repository.WeighInSearch
import java.time.LocalDate

/**
 * The backwards search of Today's Weight card (docs/ux-home.md §5.6): the Weight detail's
 * [WeighInSearch], up to [WeighInSearch.LOOK_BACK_YEARS] years back, with the same blocks and
 * cache keys, so opening one after the other costs no new request. Unit-tested in
 * TodayWeighInSearchTest; the ViewModel runs it in its own job, so the day never waits for it.
 */
class TodayWeighInSearch(
    private val repository: GarminRepository,
    private val clock: () -> LocalDate,
) {
    /**
     * The search's answer for [date]: the weigh-in it found, a loaded null when there is
     * none in its look-back, or its failure. With [network], the blocks the cache does
     * not hold are quiet reads ([GarminRepository.quietly]): a 429, or a running cooldown, fails
     * at once without a retry or a sync-status message. Without, only the cache answers, and null
     * means it cannot.
     */
    suspend fun search(date: LocalDate, network: Boolean): Part<WeightEntry?>? = if (network) {
        part(repository.quietly { lookup(date) })
    } else {
        repository.cachedOnly { lookup(date) }
            ?.takeIf { it !is WeighInLookup.Failed }
            ?.let { part(it) }
    }

    private suspend fun lookup(date: LocalDate): WeighInLookup =
        WeighInSearch(repository).latestUpTo(
            end = WeighInSearch.endBefore(date),
            coverFrom = WeighInSearch.lookBackStart(date),
            today = clock(),
        )

    companion object {
        /**
         * True when the Weight card of [parts] needs the search: the day's weight part loaded
         * without a weigh-in on or before the day (its own or Garmin's `previousDateWeight`, which
         * reach back to [WeighInSearch.endBefore] of the day), and the search has not answered.
         */
        fun needed(parts: TodayParts): Boolean {
            val history = parts.weighIns?.valueOrNull ?: return false
            return parts.weighInSearch !is Part.Loaded &&
                LatestWeighIn.of(history, parts.date) == null
        }

        private fun part(found: WeighInLookup): Part<WeightEntry?> = when (found) {
            is WeighInLookup.Found -> Part.Loaded(found.weighIn)
            WeighInLookup.None -> Part.Loaded(null)
            is WeighInLookup.Failed -> Part.Failed(found.error)
        }
    }
}
