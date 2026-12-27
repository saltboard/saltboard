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
 * The most days per call are in android/docs/architecture.md section 3, "Ranges".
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
}

object GarminEndpoints {
    const val HOST = "personal.connectapi.garmin.com"
    const val BASE_URL = "https://$HOST/"
    const val TOKEN_URL = "${BASE_URL}personalapitoken-service/personal-api/personal-api-key/token"
}
