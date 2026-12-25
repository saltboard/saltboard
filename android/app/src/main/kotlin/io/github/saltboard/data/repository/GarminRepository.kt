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
import io.github.saltboard.data.network.QuietRequest
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * The only entry point of feature code into Garmin data.
 *
 * - Every function is main-safe (`suspend`, switches to IO internally) and throws only
 *   [io.github.saltboard.data.error.GarminException].
 * - `null` / empty list = Garmin has no data for that day/period.
 * - Range functions accept any length; they split the range to respect [GarminLimits]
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

    /**
     * The daily summaries of one [page] of [SummaryPages] (at most 365 days) in a single request,
     * not in 28-day buckets, so three years cost four. A page Garmin answers with 404 is empty. The
     * default reads [dailySummaries].
     */
    suspend fun dailySummaryPage(page: DateRange): List<DailySummaryV2> = dailySummaries(page)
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

    /**
     * The details (track and metric series) of an activity; null when Garmin has none. Garmin's
     * 404 for them means none too: it is cached like an empty answer under the activity max age
     * and never replaces details already cached, so it is not an error.
     */
    suspend fun activityDetails(id: Long, refresh: Boolean = false): ActivityDetails?

    /**
     * Downloads the original FIT file (zip) to [target], at most
     * [io.github.saltboard.data.fit.FitLimits.MAX_DOWNLOAD_BYTES]; a larger file is stopped there
     * and deleted ([ActivityFileDownload.TooLarge]).
     */
    suspend fun downloadActivityFile(id: Long, target: File): ActivityFileDownload

    // ---------------------------------------------------------------- profile
    suspend fun heartRateZones(refresh: Boolean = false): List<HeartRateZones>
    suspend fun userSettings(refresh: Boolean = false): UserSettings?

    /** Drops all cached responses (logout, "clear cache"). */
    suspend fun clearCache()

    // ---------------------------------------------------------------- freshness (smart auto-refresh)

    /** Whether Garmin was reachable on the last request (offline → screens show "Offline · saved 14:05"). */
    val syncStatus: StateFlow<SyncStatus>

    /**
     * Runs [block] (calls to this repository) and returns its value with the fetch time of the oldest live
     * data it used (null when everything it used is final). Screens show it as "as of 14:05" and pass it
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
    suspend fun <T> cachedOnly(block: suspend () -> T): T? = runCacheOnly(block = block)

    /**
     * [cachedOnly] for [today], and where the cache does not have all of it, for the newest of the
     * [EARLIER_CUT_DAYS] days before that it does have. The first opening of a day finds nothing
     * under its date: a range up to today has another key every day, while the one of yesterday is
     * still there. [block] gets the day it is to read; every range inside ends with that day.
     *
     * Only for a screen that names the age or the day of what it shows. A hit may be days old, so it
     * never means that there is nothing to fetch.
     */
    suspend fun <T> newestCached(today: LocalDate, block: suspend (LocalDate) -> T): T? =
        (0L..EARLIER_CUT_DAYS).firstNotNullOfOrNull { back ->
            val day = today.minusDays(back)
            runCacheOnly(asOf = day) { block(day) }
        }

    /**
     * Runs [block] (calls to this repository) as quiet reads ([QuietRequest],
     * android/docs/architecture.md section 10.2): for searches that fill one line of a screen, such
     * as the VO2max detail's last change.
     */
    suspend fun <T> quietly(block: suspend () -> T): T = withContext(QuietRequest()) { block() }

    /**
     * True when data fetched at [updatedAtMillis] whose newest day is [lastDate] should be refetched now
     * (today after 5 min, yesterday after 30 min until noon, never for settled days). Null = final data.
     */
    fun isStale(updatedAtMillis: Long?, lastDate: LocalDate): Boolean
}

/** What [GarminRepository.downloadActivityFile] did. */
enum class ActivityFileDownload {
    /** The whole file is in the target. */
    Saved,

    /** Garmin has no file (204 / empty body); nothing written. */
    NoFile,

    /**
     * Larger than [io.github.saltboard.data.fit.FitLimits.MAX_DOWNLOAD_BYTES]: the download
     * stopped at the cap and nothing is kept.
     */
    TooLarge,
}
