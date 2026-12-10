// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import java.time.LocalDate
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

/**
 * Garmin Personal API data endpoints (base URL [GarminEndpoints.BASE_URL]).
 *
 * Every call returns the raw body: [GarminApiExecutor] handles auth, 204/empty bodies, retries,
 * caching and decoding. `LocalDate` parameters are sent as `YYYY-MM-DD` (their `toString()`).
 * Max range per call: see [GarminLimits].
 */
interface GarminApi {
    // ------------------------------------------------------------ daily summary
    @GET("usersummary-service/usersummary/daily")
    suspend fun dailySummary(@Query("calendarDate") date: LocalDate): Response<ResponseBody>

    @GET("usersummary-service/v2/dailysummaries")
    suspend fun dailySummaries(
        @Query("startDate") start: LocalDate,
        @Query("endDate") end: LocalDate,
    ): Response<ResponseBody>

    @GET("usersummary-service/stats/steps/daily/{start}/{end}")
    suspend fun stepsDaily(
        @Path("start") start: LocalDate,
        @Path("end") end: LocalDate,
    ): Response<ResponseBody>

    @GET("usersummary-service/stats/stress/daily/{start}/{end}")
    suspend fun stressDaily(
        @Path("start") start: LocalDate,
        @Path("end") end: LocalDate,
    ): Response<ResponseBody>

    @GET("usersummary-service/stats/hydration/daily/{start}/{end}")
    suspend fun hydrationDaily(
        @Path("start") start: LocalDate,
        @Path("end") end: LocalDate,
    ): Response<ResponseBody>

    // ------------------------------------------------------------ sleep
    @GET("sleep-service/sleep/dailySleep")
    suspend fun dailySleep(@Query("date") date: LocalDate): Response<ResponseBody>

    @GET("sleep-service/sleep/dailySleepSummariesByDate")
    suspend fun sleepSummaries(
        @Query("startDate") start: LocalDate,
        @Query("endDate") end: LocalDate,
    ): Response<ResponseBody>

    // ------------------------------------------------------------ HRV
    @GET("hrv-service/hrv/{date}")
    suspend fun hrv(@Path("date") date: LocalDate): Response<ResponseBody>

    @GET("hrv-service/hrv/daily/{start}/{end}")
    suspend fun hrvDaily(
        @Path("start") start: LocalDate,
        @Path("end") end: LocalDate,
    ): Response<ResponseBody>

    // ------------------------------------------------------------ wellness
    @GET("wellness-service/wellness/dailyHeartRate")
    suspend fun dailyHeartRate(@Query("date") date: LocalDate): Response<ResponseBody>

    @GET("wellness-service/wellness/bodyBattery/reports/daily")
    suspend fun bodyBattery(
        @Query("startDate") start: LocalDate,
        @Query("endDate") end: LocalDate,
    ): Response<ResponseBody>

    @GET("wellness-service/wellness/daily/spo2acclimation/{date}")
    suspend fun spo2Acclimation(@Path("date") date: LocalDate): Response<ResponseBody>

    @GET("wellnessactivity-service/activity/summary/range/{start}/{end}")
    suspend fun wellnessActivities(
        @Path("start") start: LocalDate,
        @Path("end") end: LocalDate,
    ): Response<ResponseBody>

    // ------------------------------------------------------------ fitness, body
    @GET("metrics-service/metrics/maxmet/daily/{start}/{end}")
    suspend fun maxMet(
        @Path("start") start: LocalDate,
        @Path("end") end: LocalDate,
    ): Response<ResponseBody>

    @GET("fitnessage-service/fitnessage/v2/{date}")
    suspend fun fitnessAge(@Path("date") date: LocalDate): Response<ResponseBody>

    @GET("weight-service/weight/range/{start}/{end}")
    suspend fun weightRange(
        @Path("start") start: LocalDate,
        @Path("end") end: LocalDate,
        @Query("includeAll") includeAll: Boolean = true,
    ): Response<ResponseBody>

    @GET("weight-service/weight/all/{start}/{end}")
    suspend fun weightAll(
        @Path("start") start: LocalDate,
        @Path("end") end: LocalDate,
    ): Response<ResponseBody>

    // ------------------------------------------------------------ activities
    @GET("activitylist-service/activities/search/activities")
    suspend fun searchActivities(
        @Query("start") start: Int,
        @Query("limit") limit: Int,
        @Query("startDate") startDate: LocalDate? = null,
        @Query("endDate") endDate: LocalDate? = null,
        @Query("activityType") activityType: String? = null,
    ): Response<ResponseBody>

    @GET("activity-service/activity/{id}")
    suspend fun activity(@Path("id") id: Long): Response<ResponseBody>

    @GET("activity-service/activity/{id}/details")
    suspend fun activityDetails(@Path("id") id: Long): Response<ResponseBody>

    /** ZIP archive with the original FIT file. Stream it, do not buffer. */
    @Streaming
    @GET("download-service/files/activity/{id}")
    suspend fun activityFile(@Path("id") id: Long): Response<ResponseBody>

    // ------------------------------------------------------------ profile
    @GET("biometric-service/heartRateZones/v2")
    suspend fun heartRateZones(): Response<ResponseBody>

    @GET("userprofile-service/userprofile/settings")
    suspend fun userSettings(): Response<ResponseBody>
}

object GarminEndpoints {
    const val HOST = "personal.connectapi.garmin.com"
    const val BASE_URL = "https://$HOST/"
    const val TOKEN_URL = "${BASE_URL}personalapitoken-service/personal-api/personal-api-key/token"

    /** Where the user creates a Personal API key. */
    const val CREATE_KEY_URL = "https://connect.garmin.com/app/settings/personalApiToken"
}

/**
 * Maximum number of days per request (both ends included). Documented limits where Garmin states
 * them; otherwise the largest range verified with a real call (2026-12-02): weight 1 year, HRV/maxmet 28 days.
 */
object GarminLimits {
    const val DAILY_SUMMARIES_DAYS = 365
    const val STEPS_DAYS = 28
    const val STRESS_DAYS = 28
    const val HYDRATION_DAYS = 31
    const val SLEEP_SUMMARIES_DAYS = 31
    const val BODY_BATTERY_DAYS = 31
    const val HRV_DAYS = 28
    const val MAXMET_DAYS = 28
    const val WEIGHT_DAYS = 365

    /** 28 days verified (`wellness_activities_28d`); 31 was never tried. */
    const val WELLNESS_ACTIVITIES_DAYS = 28

    /** Page size of the activity search. */
    const val ACTIVITY_PAGE = 20

    /** Safety cap when paging through all activities of a period. */
    const val ACTIVITY_MAX_PER_PERIOD = 1000

    /** Page size of sweeps through whole periods and the activity index. */
    const val ACTIVITY_SWEEP_PAGE = 100

    /**
     * The largest activity-search page verified against Garmin (`limit=40`,
     * `fixtures/personal-api/index.json`). Sweeps ask for [ACTIVITY_SWEEP_PAGE] rows, but a page
     * with at least this many rows is never taken as the last one: if Garmin capped `limit`
     * silently, stopping at the first "short" page would lose activities.
     */
    const val ACTIVITY_VERIFIED_PAGE = 40

    /**
     * True when a search page of [rows] rows (asked for [requested]) is the last one. Costs one
     * extra (empty) request only when the real last page has between [ACTIVITY_VERIFIED_PAGE] and
     * [requested] - 1 rows.
     */
    fun isLastActivityPage(rows: Int, requested: Int): Boolean =
        rows < minOf(requested, ACTIVITY_VERIFIED_PAGE)
}
