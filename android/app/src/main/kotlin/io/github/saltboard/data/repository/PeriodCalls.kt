// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightHistory
import java.time.LocalDate

/**
 * One request behind a Week/Month page. [name] names it in prefetch keys
 * (`period/<range>/<name>`).
 */
class PeriodCall<T> internal constructor(
    val name: String,
    private val call: suspend GarminRepository.(DateRange, LocalDate, Boolean) -> T,
) {
    /**
     * Asks [repository] for this part of [range] (from the cache when it is fresh, else Garmin);
     * [today] places the fitness age of a running period.
     */
    suspend fun load(
        repository: GarminRepository,
        range: DateRange,
        today: LocalDate,
        refresh: Boolean = false,
    ): T = repository.call(range, today, refresh)
}

/**
 * The requests behind a Week/Month page, defined once: Trends and prefetch
 * (`RepositoryPrefetchTarget`) ask for the same cache keys (architecture.md section 10.1). Each
 * one is loaded on its own, so one slow or failing request holds only its own card (section 3
 * "Per-card loading").
 */
object PeriodCalls {
    val days = PeriodCall<List<DailySummaryV2>>("days") { r, _, f -> dailySummaries(r, f) }
    val sleep = PeriodCall<List<DailySleep>>("sleep") { r, _, f -> sleepSummaries(r, f) }
    val hrv = PeriodCall<List<HrvSummary>>("hrv") { r, _, f -> hrvSummaries(r, f) }
    val activities = PeriodCall<List<ActivityListItem>>("activities") { r, _, f ->
        activitiesIn(r, f)
    }
    val maxMetrics = PeriodCall<List<MaxMetDay>>("maxmet") { r, _, f -> maxMetrics(r, f) }

    /** The weigh-ins with the latest one before the period (no extra call). */
    val weight = PeriodCall<WeightHistory>("weight") { r, _, f -> weightHistory(r, f) }

    /** The daily summaries of the 28 days before the period ([ScreenRequests.periodBaseline]). */
    val baseline = PeriodCall<List<DailySummaryV2>>("baseline") { r, _, f ->
        dailySummaries(ScreenRequests.periodBaseline(r), f)
    }

    /** The fitness age at the period's end, or today while it runs ([ScreenRequests]). */
    val fitnessAge = PeriodCall<FitnessAge?>("fitnessage") { r, today, f ->
        fitnessAge(ScreenRequests.periodFitnessDate(r, today), f)
    }

    /** A period's own parts: loaded for the shown period and for its comparison period. */
    val own: List<PeriodCall<*>> = listOf(days, sleep, hrv, activities, maxMetrics, weight)

    /** Loaded for the shown period only: its baseline and fitness age. */
    val context: List<PeriodCall<*>> = listOf(baseline, fitnessAge)
}
