// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.data.model.WeightEntry
import java.time.LocalDate

/**
 * The backwards search for the latest weigh-in as a card's own part: Today's Weight card
 * (docs/ux-home.md §5.6) and the Week/Month Weight card (#143). It is the Weight detail's
 * [WeighInSearch], up to [WeighInSearch.LOOK_BACK_YEARS] years back, with the same blocks and
 * cache keys, so opening one screen after another costs no new request. The callers run it in
 * its own job, so nothing else waits for it.
 */
class QuietWeighInSearch(
    private val repository: GarminRepository,
    private val clock: AppClock,
) {
    /**
     * The latest weigh-in before the 28-day bucket that holds [day] ([WeighInSearch.endBefore]:
     * the request of [day] or of a period starting on [day] covers the days after it, with
     * Garmin's `previousDateWeight`): the weigh-in it found, a loaded null when there is none in
     * its look-back, or its failure. With [network], the blocks the cache does not hold are quiet
     * reads ([GarminRepository.quietly]): a 429, or a running cooldown, fails at once without a
     * retry or a sync-status message. Without, only the cache answers, and null means it cannot.
     */
    suspend fun search(day: LocalDate, network: Boolean): Part<WeightEntry?>? = if (network) {
        part(repository.quietly { lookup(day) })
    } else {
        repository.cachedOnly { lookup(day) }
            ?.takeIf { it !is WeighInLookup.Failed }
            ?.let { part(it) }
    }

    private suspend fun lookup(day: LocalDate): WeighInLookup =
        WeighInSearch(repository).latestUpTo(
            end = WeighInSearch.endBefore(day),
            coverFrom = WeighInSearch.lookBackStart(day),
            today = clock.today(),
        )

    private fun part(found: WeighInLookup): Part<WeightEntry?> = when (found) {
        is WeighInLookup.Found -> Part.Loaded(found.weighIn)
        WeighInLookup.None -> Part.Loaded(null)
        is WeighInLookup.Failed -> Part.Failed(found.error)
    }
}
