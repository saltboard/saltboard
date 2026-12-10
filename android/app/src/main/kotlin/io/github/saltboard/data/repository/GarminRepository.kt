// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HeartRateZones
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.HydrationDay
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.RawJson
import io.github.saltboard.data.model.Spo2Day
import io.github.saltboard.data.model.StepsDay
import io.github.saltboard.data.model.StressDay
import io.github.saltboard.data.model.UserSettings
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.StateFlow

/**
 * The only entry point of feature code into Garmin data.
 *
 * - Every function is main-safe (`suspend`, switches to IO internally) and throws only
 *   [io.github.saltboard.data.network.GarminException].
 * - `null` / empty list = Garmin has no data for that day/period.
 * - Range functions accept any length; they split the range to respect [io.github.saltboard.data.network.GarminLimits]
 *   and merge the results (sorted by date, oldest first). Ranges are clipped to today.
 * - Results are cached (memory + disk). `refresh = true` bypasses the cache lookup (pull-to-refresh).
 */
interface GarminRepository {
    // ---------------------------------------------------------------- one day
    suspend fun dailySummary(date: LocalDate, refresh: Boolean = false): DailySummary?
    suspend fun sleep(date: LocalDate, refresh: Boolean = false): DailySleep?
    suspend fun hrv(date: LocalDate, refresh: Boolean = false): HrvDay?
    suspend fun heartRate(date: LocalDate, refresh: Boolean = false): HeartRateDay?
    suspend fun spo2(date: LocalDate, refresh: Boolean = false): Spo2Day?
    suspend fun fitnessAge(date: LocalDate, refresh: Boolean = false): FitnessAge?

    // ---------------------------------------------------------------- ranges (chunked)
    suspend fun dailySummaries(range: DateRange, refresh: Boolean = false): List<DailySummaryV2>
    suspend fun sleepSummaries(range: DateRange, refresh: Boolean = false): List<DailySleep>
    suspend fun hrvSummaries(range: DateRange, refresh: Boolean = false): List<HrvSummary>
    suspend fun bodyBattery(range: DateRange, refresh: Boolean = false): List<BodyBatteryDay>
    suspend fun steps(range: DateRange, refresh: Boolean = false): List<StepsDay>
    suspend fun stress(range: DateRange, refresh: Boolean = false): List<StressDay>
    suspend fun hydration(range: DateRange, refresh: Boolean = false): List<HydrationDay>
    suspend fun maxMetrics(range: DateRange, refresh: Boolean = false): List<MaxMetDay>

    /** All weigh-ins of the range, oldest first. Weight in grams. */
    suspend fun weighIns(range: DateRange, refresh: Boolean = false): List<WeightEntry>

    /**
     * [weighIns] plus the latest weigh-in before the range, read from the same responses (no extra
     * call). The default has no "before" weigh-in; the real repository reads `previousDateWeight`.
     */
    suspend fun weightHistory(range: DateRange, refresh: Boolean = false): WeightHistory =
        WeightHistory(weighIns(range, refresh), null)

    /**
     * The weigh-ins of one aligned search [block] ([WeighInSearch.blocks], at most 365 days) in a
     * single request, not in 28-day buckets, so the backwards search for the latest weigh-in costs
     * one call per block. A block Garmin answers with 404 is empty. The default reads [weighIns].
     */
    suspend fun weighInBlock(block: DateRange, refresh: Boolean = false): List<WeightEntry> =
        weighIns(block, refresh)
    suspend fun wellnessActivities(range: DateRange, refresh: Boolean = false): RawJson?

    // ---------------------------------------------------------------- activities

    /** One page of the activity list, newest first. [start] is the offset. */
    suspend fun activities(
        start: Int,
        limit: Int,
        range: DateRange? = null,
        activityType: String? = null,
        refresh: Boolean = false,
    ): List<ActivityListItem>

    /** Every activity started within [range] (pages through the search), newest first. */
    suspend fun activitiesIn(range: DateRange, refresh: Boolean = false): List<ActivityListItem>

    suspend fun activity(id: Long, refresh: Boolean = false): Activity?
    suspend fun activityDetails(id: Long, refresh: Boolean = false): ActivityDetails?

    /** Downloads the original FIT file (zip) to [target]. Returns false if Garmin has no file. */
    suspend fun downloadActivityFile(id: Long, target: File): Boolean

    // ---------------------------------------------------------------- profile
    suspend fun heartRateZones(refresh: Boolean = false): List<HeartRateZones>
    suspend fun userSettings(refresh: Boolean = false): UserSettings?

    // ---------------------------------------------------------------- aggregates for screens

    /** Everything Today needs, loaded in parallel; a failing part does not fail the others. */
    suspend fun day(date: LocalDate, refresh: Boolean = false): DaySnapshot

    /** Everything Week/Month need, loaded in parallel; a failing part does not fail the others. */
    suspend fun period(range: DateRange, refresh: Boolean = false): PeriodSnapshot

    /** Drops all cached responses (logout, "clear cache"). */
    suspend fun clearCache()

    // ---------------------------------------------------------------- freshness (smart auto-refresh)

    /** Whether Garmin was reachable on the last request (offline → screens show "Offline · updated 14:05"). */
    val syncStatus: StateFlow<SyncStatus>

    /**
     * Runs [block] (calls to this repository) and returns its value with the fetch time of the oldest live
     * data it used (null when everything it used is final). Screens show it as "Updated 3 min ago" and pass it
     * to [isStale] to decide whether to refresh on resume.
     */
    suspend fun <T> withDataAge(block: suspend () -> T): Fetched<T>

    /**
     * Runs [block] (calls to this repository) answered only from the cache, stale entries included, and
     * never from Garmin: its value, or null when anything it needed is not cached. Screens use it to show a
     * swiped-to day or period at once (prefetched or seen before) instead of a skeleton; combined with
     * [withDataAge] they learn whether the cached data is stale and needs a refresh behind it. [block] should
     * return a non-null value, or a complete result cannot be told from a miss.
     */
    suspend fun <T> cachedOnly(block: suspend () -> T): T? = runCacheOnly(block)

    /**
     * True when data fetched at [updatedAtMillis] whose newest day is [lastDate] should be refetched now
     * (today after 5 min, yesterday after 30 min until noon, never for settled days). Null = final data.
     */
    fun isStale(updatedAtMillis: Long?, lastDate: LocalDate): Boolean
}
