// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.WeightHistory

/**
 * One request behind a page of Trends. [name] names it in prefetch keys
 * (`period/<range>/<name>`).
 */
class PeriodCall<T> internal constructor(
    val name: String,
    private val call: suspend GarminRepository.(DateRange, Boolean) -> T,
) {
    /**
     * Asks [repository] for this part of [range]: from the cache when it is fresh, else Garmin.
     */
    suspend fun load(repository: GarminRepository, range: DateRange, refresh: Boolean = false): T =
        repository.call(range, refresh)
}

/**
 * The requests behind a page of Trends, defined once: Trends and prefetch
 * (`RepositoryPrefetchTarget`) ask for the same cache keys (architecture.md section 10.1). Each
 * one is loaded on its own, so one slow or failing request holds only its own card (section 3
 * "Per-card loading").
 */
object PeriodCalls {
    val days = PeriodCall<List<DailySummaryV2>>("days") { r, f -> dailySummaries(r, f) }
    val sleep = PeriodCall<List<DailySleep>>("sleep") { r, f -> sleepSummaries(r, f) }
    val hrv = PeriodCall<List<HrvSummary>>("hrv") { r, f -> hrvSummaries(r, f) }
    val activities = PeriodCall<List<ActivityListItem>>("activities") { r, f ->
        activitiesIn(r, f)
    }
    val weight = PeriodCall<WeightHistory>("weight") { r, f -> weightHistory(r, f) }

    /** The daily summaries of the 28 days before the period ([ScreenRequests.periodBaseline]). */
    val baseline = PeriodCall<List<DailySummaryV2>>("baseline") { r, f ->
        dailySummaries(ScreenRequests.periodBaseline(r), f)
    }

    /** What a period is compared by: loaded for the period before it as well. */
    val compared: List<PeriodCall<*>> = listOf(days, sleep, hrv, activities)

    /** Loaded for the shown period only: its weigh-ins and its baseline. */
    val shownOnly: List<PeriodCall<*>> = listOf(weight, baseline)
}
