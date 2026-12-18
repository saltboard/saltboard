// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.data.devlog.DeveloperOptions
import io.github.saltboard.data.devlog.NetworkLogEntry
import io.github.saltboard.data.devlog.NetworkLogEntry.Body
import io.github.saltboard.data.devlog.NetworkLogEntry.Kind
import io.github.saltboard.data.devlog.NetworkLogLevel

/**
 * The developer options and their network log as the QA screenshots job shows them (#224): the
 * synthetic account renders without HTTP, so the log is filled with made-up entries instead.
 * Nothing in them comes from a real account: small made-up ids, dates of the render and short
 * synthetic bodies. Every status the rows show is there: 2xx, 404, 429, 5xx, a network error,
 * cache decisions and a failed load, at both levels.
 */
object SyntheticNetworkLog {
    /** Basic entries first (older), then extended ones, oldest first. */
    private val BASIC = listOf(
        request("GET", "/usersummary-service/usersummary/daily?{query}", 200, 182),
        NetworkLogEntry(
            level = NetworkLogLevel.Basic,
            kind = Kind.CacheFresh,
            target = "sleep/{date}",
        ),
        request("GET", "/hrv-service/hrv/{date}", 200, 240),
        request("GET", "/metrics-service/metrics/maxmet/daily/{date}/{date}", 500, 1210),
        NetworkLogEntry(
            level = NetworkLogLevel.Basic,
            kind = Kind.LoadFailed,
            target = "vo2max/{date}/{date}",
            detail = "Http 500",
        ),
        request("GET", "/wellness-service/wellness/dailyHeartRate?{query}", 429, 95),
        NetworkLogEntry(
            level = NetworkLogLevel.Basic,
            kind = Kind.CacheStale,
            target = "heart-rate/{date}",
            detail = "RateLimited",
        ),
        request("GET", "/activitylist-service/activities/search/activities?{query}", null, 20_004)
            .copy(detail = "SocketTimeoutException"),
    )

    private val EXTENDED = listOf(
        NetworkLogEntry(
            level = NetworkLogLevel.Extended,
            kind = Kind.Request,
            method = "GET",
            target = "/activity-service/activity/1002",
            status = 200,
            durationMillis = 310,
            body = Body.Text(
                """{"activityId":1002,"activityName":"Synthetic run","distance":5012.0}""",
                truncated = false,
            ),
        ),
        NetworkLogEntry(
            level = NetworkLogLevel.Extended,
            kind = Kind.Request,
            method = "GET",
            target = "/download-service/files/activity/1002",
            status = 200,
            durationMillis = 842,
            body = Body.Binary(48_213),
        ),
        NetworkLogEntry(
            level = NetworkLogLevel.Extended,
            kind = Kind.Request,
            method = "GET",
            target = "/activity-service/activity/1002/details?maxChartSize=2000",
            status = 404,
            durationMillis = 128,
            body = Body.Text("""{"message":"Synthetic not found answer"}""", truncated = false),
        ),
    )

    /** The id of the newest entry once [prepare] has filled a fresh log: the ids count from 1. */
    val NEWEST_ID: Long = (BASIC.size + EXTENDED.size).toLong()

    /**
     * Turns [options] on; for the network log screens also fills the log (basic entries, then
     * extended ones, so the log ends at the extended level as after "Extended logs" is turned on).
     */
    suspend fun prepare(options: DeveloperOptions, screen: QaScreen.Kind) {
        options.setEnabled(true)
        if (screen == QaScreen.Kind.DeveloperOptions) return
        BASIC.forEach(options.log::add)
        options.setExtended(true)
        EXTENDED.forEach(options.log::add)
    }

    private fun request(method: String, path: String, status: Int?, millis: Long) = NetworkLogEntry(
        level = NetworkLogLevel.Basic,
        kind = Kind.Request,
        method = method,
        target = path,
        status = status,
        durationMillis = millis,
    )
}
