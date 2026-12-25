// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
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
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.SyncStatus
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A [GarminRepository] that answers from a [SyntheticAccount] the way Garmin and the cache would
 * in [state] ([QaState]), with no network and no disk cache. The fetch times are counted back
 * from the moment the account is seen at.
 *
 * Cached states ([QaState.Loaded], [QaState.Offline], [QaState.Old]...) answer cache-only
 * reads; the others miss them, like a fresh install. Requests then answer, fail or never return
 * as the state says. [QaDataSet.PartlyLoadedPeriod] leaves the sleep and HRV requests out of the
 * cache and keeps them in flight; [QaState.Offline] fails them with no connection instead, as a
 * phone without a connection does for what it never cached. In [QaState.AfterMidnight] the account
 * is seen on the evening before: only what ends on that day or earlier is cached
 * ([GarminRepository.newestCached]).
 */
class SyntheticGarminRepository(
    private val account: SyntheticAccount,
    private val state: QaState,
) : GarminRepository {
    override val syncStatus: StateFlow<SyncStatus> = MutableStateFlow(
        when (state) {
            QaState.Offline, QaState.AfterMidnight -> SyncStatus(offline = true)

            QaState.RateLimited, QaState.RefreshRateLimited -> SyncStatus(
                rateLimitedUntilMillis =
                    account.nowMillis + COOL_DOWN_MILLIS,
            )

            else -> SyncStatus()
        },
    )

    private val cached = state in setOf(
        QaState.Loaded,
        QaState.Offline,
        QaState.ColdStart,
        QaState.AfterMidnight,
        QaState.Old,
        QaState.RefreshFailed,
        QaState.RefreshRateLimited,
    )

    /** How old the shown data is in each state (null = final, nothing to refresh). */
    private val ageMillis: Long? = when (state) {
        QaState.Loaded -> LOADED_AGE_MILLIS
        QaState.Offline -> OFFLINE_AGE_MILLIS
        QaState.RefreshFailed, QaState.RefreshRateLimited -> OFFLINE_AGE_MILLIS
        QaState.ColdStart -> COLD_START_AGE_MILLIS
        QaState.AfterMidnight -> 0
        QaState.Old -> OLD_AGE_MILLIS
        else -> null
    }

    /**
     * One request: answered, failed or held as [state] says; [slow] is never cached. [day] is the
     * day a request is about whatever the date is; a range is cut at the day of the read instead.
     */
    private suspend fun <T> answer(
        path: String,
        refresh: Boolean,
        slow: Boolean = false,
        day: LocalDate? = null,
        value: () -> T,
    ): T {
        currentCoroutineContext()[CacheOnlyRequest]?.let { cacheOnly ->
            val upTo = day ?: cacheOnly.asOf
            val isSaved = state != QaState.AfterMidnight || upTo?.isAfter(account.today) == false
            if (cached && !slow && isSaved) return value()
            cacheOnly.onMiss()
        }
        failure(
            path,
            cacheOnly = currentCoroutineContext()[CacheOnlyRequest] != null,
            slow,
            refresh,
        )
            ?.let { throw it }
        val inFlight = state == QaState.ColdStart && (refresh || path in COLD_START_IN_FLIGHT)
        val answers = !slow && cached && !inFlight
        return if (answers) value() else awaitCancellation()
    }

    /**
     * The error [state] answers [path] with: a cache miss, HTTP 500, 429, or no connection for a
     * request offline that the cache does not hold ([slow]); null otherwise. The two states that
     * [refresh][QaState.refreshes] fail only the requests that go past the cache.
     */
    private fun failure(
        path: String,
        cacheOnly: Boolean,
        slow: Boolean,
        refresh: Boolean,
    ): GarminException? = when {
        cacheOnly -> GarminException.Network(IOException("not cached"))

        state == QaState.Failed -> GarminException.Http(SERVER_ERROR, path)

        state == QaState.RateLimited -> GarminException.RateLimited(COOL_DOWN_SECONDS)

        state == QaState.RefreshFailed && refresh -> GarminException.Http(SERVER_ERROR, path)

        state == QaState.RefreshRateLimited && refresh ->
            GarminException.RateLimited(COOL_DOWN_SECONDS)

        state == QaState.AfterMidnight || (state == QaState.Offline && slow) -> GarminException.Network(
            IOException("offline"),
        )

        else -> null
    }

    private val partlyLoaded = account.dataSet == QaDataSet.PartlyLoadedPeriod

    override suspend fun dailySummary(date: LocalDate, refresh: Boolean): DailySummary? =
        answer("/usersummary/daily", refresh, day = date) { account.dailySummary(date) }

    override suspend fun sleep(date: LocalDate, refresh: Boolean): DailySleep? =
        answer("/sleep/dailySleep", refresh, slow = partlyLoaded, date) { account.sleep(date) }

    override suspend fun hrv(date: LocalDate, refresh: Boolean): HrvDay? =
        answer("/hrv/{date}", refresh, slow = partlyLoaded, date) { account.hrv(date) }

    override suspend fun heartRate(date: LocalDate, refresh: Boolean): HeartRateDay? =
        answer("/dailyHeartRate", refresh, day = date) { account.heartRate(date) }

    override suspend fun spo2(date: LocalDate, refresh: Boolean): Spo2Day? =
        answer("/spo2acclimation", refresh, day = date) { account.spo2(date) }

    override suspend fun fitnessAge(date: LocalDate, refresh: Boolean): FitnessAge? =
        answer("/fitnessage", refresh, day = date) { account.fitnessAge(date) }

    override suspend fun dailySummaries(range: DateRange, refresh: Boolean): List<DailySummaryV2> =
        answer("/v2/dailysummaries", refresh) { account.dailySummaries(range) }

    override suspend fun sleepSummaries(range: DateRange, refresh: Boolean): List<DailySleep> =
        answer("/dailySleepSummaries", refresh, slow = partlyLoaded) {
            account.sleepSummaries(range)
        }

    override suspend fun hrvSummaries(range: DateRange, refresh: Boolean): List<HrvSummary> =
        answer("/hrv/daily", refresh, slow = partlyLoaded) { account.hrvSummaries(range) }

    override suspend fun bodyBattery(range: DateRange, refresh: Boolean): List<BodyBatteryDay> =
        answer("/bodyBattery/reports/daily", refresh) { account.bodyBattery(range) }

    override suspend fun steps(range: DateRange, refresh: Boolean): List<StepsDay> =
        answer("/stats/steps", refresh) { account.steps(range) }

    override suspend fun stress(range: DateRange, refresh: Boolean): List<StressDay> =
        answer("/stats/stress", refresh) { account.stress(range) }

    override suspend fun hydration(range: DateRange, refresh: Boolean): List<HydrationDay> =
        answer("/stats/hydration", refresh) { account.hydration(range) }

    override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> =
        answer("/maxmet/daily", refresh) { account.maxMetrics(range) }

    override suspend fun weighIns(range: DateRange, refresh: Boolean): List<WeightEntry> =
        answer("/weight/range", refresh) { account.weighIns(range) }

    override suspend fun wellnessActivities(range: DateRange, refresh: Boolean): RawJson? =
        answer("/wellness-activities", refresh) { null }

    override suspend fun activities(
        start: Int,
        limit: Int,
        range: DateRange?,
        activityType: String?,
        refresh: Boolean,
    ): List<ActivityListItem> = answer(
        "/activities/search",
        refresh,
        day = range?.endInclusive ?: account.today,
    ) {
        account.activities
            .filter { range == null || it.start.toLocalDate() in range }
            .filter { activityType == null || it.type.typeKey == activityType }
            .drop(start)
            .take(limit)
            .map(account::listItem)
    }

    override suspend fun activitiesIn(range: DateRange, refresh: Boolean): List<ActivityListItem> =
        activities(0, Int.MAX_VALUE, range, null, refresh)

    override suspend fun activity(id: Long, refresh: Boolean): Activity? =
        answer("/activity/{id}", refresh) { account.activity(id)?.let(account::activityModel) }

    /** No details: the synthetic activities have no GPS track and no chart series. */
    override suspend fun activityDetails(id: Long, refresh: Boolean): ActivityDetails? =
        answer("/activity/{id}/details", refresh) { null }

    /** The activity's synthetic FIT file from the test fixtures (`fixtures/fit/`). */
    override suspend fun downloadActivityFile(id: Long, target: File): ActivityFileDownload {
        // Offline only the newest file of an outing is on the phone.
        val newest = id == account.activities.firstOrNull()?.id
        val notSaved = if (account.dataSet == QaDataSet.FileNotSaved) {
            newest
        } else {
            state == QaState.Offline && newestSessions(account.dataSet) > 1 && !newest
        }
        val activity = answer("/download/{id}", refresh = false, notSaved) { account.activity(id) }
            ?: return ActivityFileDownload.NoFile
        val fixture = javaClass.classLoader?.getResource("fixtures/${activity.fitFixture}")
            ?: return ActivityFileDownload.NoFile
        target.parentFile?.mkdirs()
        target.writeBytes(fixture.readBytes())
        return ActivityFileDownload.Saved
    }

    override suspend fun heartRateZones(refresh: Boolean): List<HeartRateZones> =
        answer("/hrZones", refresh) { account.heartRateZones }

    override suspend fun userSettings(refresh: Boolean): UserSettings? =
        answer("/user-settings", refresh) { account.userSettings }

    override suspend fun clearCache() = Unit

    override suspend fun <T> withDataAge(block: suspend () -> T): Fetched<T> {
        val value = block()
        val fetchedAt = ageMillis?.let { account.nowMillis - it }
        return Fetched(value, fetchedAt, fetchedAt)
    }

    /** Offline, after a cold start and after midnight the shown data is old enough to refresh. */
    override fun isStale(updatedAtMillis: Long?, lastDate: LocalDate): Boolean =
        updatedAtMillis != null &&
            state in setOf(QaState.Offline, QaState.ColdStart, QaState.AfterMidnight)

    private companion object {
        const val SERVER_ERROR = 500
        const val COOL_DOWN_SECONDS = 600L
        const val COOL_DOWN_MILLIS = COOL_DOWN_SECONDS * 1_000
        const val LOADED_AGE_MILLIS = 2 * 60_000L
        const val OFFLINE_AGE_MILLIS = 3 * 3_600_000L
        const val COLD_START_AGE_MILLIS = 10 * 3_600_000L

        /**
         * What a cold start waits for: every screen reads the daily summaries from the cache
         * first, so it shows them while the request behind them keeps the refresh in flight.
         */
        val COLD_START_IN_FLIGHT = setOf("/usersummary/daily", "/v2/dailysummaries")
        const val OLD_AGE_MILLIS = 48 * 3_600_000L
    }
}
