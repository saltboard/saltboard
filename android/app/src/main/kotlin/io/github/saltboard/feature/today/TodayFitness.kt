// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/*
 * Today's Fitness card (docs/ux-fitness-metrics.md §2.1, docs/ux-home.md §5.6): shown every day
 * with the latest VO2max estimate on or before the shown day and the latest fitness age on or
 * before it (the day's own, else one of the [FitnessMath.AGE_LOOK_BACK_DAYS] days before). It
 * loads beside the day's parts, on its own (android/docs/architecture.md §3 "Per-card loading").
 * Unit-tested in TodayFitnessTest.
 */

/** One load of the Fitness card: the card (null = nothing to show) and its first failed request. */
data class FitnessLoad(val card: FitnessCardModel?, val failure: Part.Failed?)

/** Loads Today's Fitness card through [repository]. */
class TodayFitness(private val repository: GarminRepository) {
    /**
     * The card of [date] from the cache alone (stale entries included, never Garmin), so a day
     * seen or loaded before shows it at once; null when anything it reads is not cached.
     */
    suspend fun cached(date: LocalDate): Section<FitnessCardModel>? =
        repository.cachedOnly { load(date, refresh = false) }?.let { resolve(it, shown = null) }

    /**
     * Loads the card of [date]: the latest fitness age ([latestAge]) and, in parallel, the VO2max
     * estimates of the [FitnessMath.CHANGE_DAYS] days up to it (its change line); only when those
     * hold none, the year before them for the last older estimate. Settled days come from the
     * cache, so a past day costs requests once; a failure is captured, never thrown.
     */
    suspend fun load(date: LocalDate, refresh: Boolean): FitnessLoad = coroutineScope {
        val age = async { latestAge(date, refresh) }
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
        val (ageDay, ageDate) = age.await()
        val estimates = FitnessMath.vo2Estimates(older?.valueOrNull.orEmpty() + recentDays)
        FitnessLoad(
            card = FitnessMath.card(estimates, ageDay.valueOrNull, date, ageDate),
            failure = listOfNotNull(recent, older, ageDay).filterIsInstance<Part.Failed>()
                .firstOrNull(),
        )
    }

    /**
     * Garmin's fitness age of [date] and the day it is from: the day's own, else the latest of
     * the [FitnessMath.AGE_LOOK_BACK_DAYS] days before it, read newest first through the cache
     * (a day already read costs nothing) and stopping at the first value or failure. Only the
     * day itself is refreshed; the days before are read by the normal cache rules.
     */
    private suspend fun latestAge(
        date: LocalDate,
        refresh: Boolean,
    ): Pair<Part<FitnessAge?>, LocalDate> {
        var day = date
        var part = loadPart { repository.fitnessAge(date, refresh) }
        for (back in 1..FitnessMath.AGE_LOOK_BACK_DAYS) {
            if (part !is Part.Loaded || FitnessMath.fitnessAgeTile(part.value) != null) break
            day = date.minusDays(back.toLong())
            part = loadPart { repository.fitnessAge(day, refresh = false) }
        }
        return part to day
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
            load.failure == null -> load.card?.let { Section.Shown(it) } ?: Section.Hidden
            shown is Section.Shown -> shown
            else -> Section.Failed(load.failure.error)
        }
    }
}
