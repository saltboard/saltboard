// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/*
 * Today's Fitness card (docs/ux-fitness-metrics.md §2.1, docs/ux-home.md §5.6): shown every day
 * with the latest VO2max estimate on or before the shown day and that day's fitness age. It loads
 * beside the day's parts, on its own (android/docs/architecture.md §3 "Per-card loading").
 * Unit-tested in TodayFitnessTest.
 */

/** One load of the Fitness card: the card (null = nothing to show) and its first failure. */
data class FitnessLoad(val card: FitnessCardModel?, val error: GarminException?)

/** Loads Today's Fitness card through [repository]. */
class TodayFitness(private val repository: GarminRepository) {
    /**
     * The card of [date] from the cache alone (stale entries included, never Garmin), so a day
     * seen or loaded before shows it at once; null when anything it reads is not cached.
     */
    suspend fun cached(date: LocalDate): Section<FitnessCardModel>? =
        repository.cachedOnly { load(date, refresh = false) }?.let { resolve(it, shown = null) }

    /**
     * Loads the card of [date]: the day's fitness age and, in parallel, the VO2max estimates of
     * the [FitnessMath.CHANGE_DAYS] days up to it (its change line); only when those hold none,
     * the year before them for the last older estimate. Settled days come from the cache, so a
     * past day costs requests once; a failure is captured, never thrown.
     */
    suspend fun load(date: LocalDate, refresh: Boolean): FitnessLoad = coroutineScope {
        val age = async { loadPart { repository.fitnessAge(date, refresh) } }
        val recentRange = DateRange(date.minusDays(FitnessMath.CHANGE_DAYS.toLong()), date)
        val recent = loadPart { repository.maxMetrics(recentRange, refresh) }
        val recentDays = recent.valueOrNull.orEmpty()
        val noRecent =
            FitnessMath.latestOnOrBefore(FitnessMath.vo2Estimates(recentDays), date) == null
        val older = if (recent is Part.Loaded && noRecent) {
            val olderRange =
                DateRange(date.minusDays(OLDEST_VO2_DAYS), recentRange.start.minusDays(1))
            loadPart { repository.maxMetrics(olderRange, refresh = false) }
        } else {
            null
        }
        val ageDay = age.await()
        val estimates = FitnessMath.vo2Estimates(older?.valueOrNull.orEmpty() + recentDays)
        FitnessLoad(
            card = FitnessMath.card(estimates, ageDay.valueOrNull, date),
            error = listOfNotNull(recent, older, ageDay).firstNotNullOfOrNull { it.errorOrNull },
        )
    }

    companion object {
        /** How far back the card looks for a VO2max estimate when the recent days have none. */
        const val OLDEST_VO2_DAYS = 365L

        /**
         * The card's section after [load]: the card, or hidden when Garmin has neither estimate.
         * After a failure the card [shown] before (from the cache or an earlier load) stays, so a
         * 429 or a lost connection never blanks it; with nothing shown the card fails with Retry,
         * since a tile left out by a failure would read as "no estimate".
         */
        fun resolve(
            load: FitnessLoad,
            shown: Section<FitnessCardModel>?,
        ): Section<FitnessCardModel> = when {
            load.error == null -> load.card?.let { Section.Shown(it) } ?: Section.Hidden
            shown is Section.Shown -> shown
            else -> Section.Failed(load.error)
        }
    }
}
