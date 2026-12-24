// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivityStreams
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.repository.SessionLoad
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Made-up sessions of 45 min (40 of them timed) for the tests of the joined view. */
internal object JoinedTestSessions {
    private val GARMIN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /**
     * The activity [id] that starts at [start] (UTC, `2031-03-05T08:00`), on a clock
     * [offsetHours] ahead.
     */
    fun activity(
        id: Long,
        start: String,
        type: String = "wakesurfing",
        name: String? = "Lagoon Bay Wakesurf",
        offsetHours: Long = 0,
        distance: Double = 6_000.0,
    ): Activity {
        val utc = LocalDateTime.parse(start)
        return Activity(
            activityId = id,
            activityName = name,
            activityTypeDTO = ActivityType(typeKey = type),
            summaryDTO = ActivitySummary(
                startTimeLocal = utc.plusHours(offsetHours).format(GARMIN),
                startTimeGMT = utc.format(GARMIN),
                duration = 2_400.0,
                elapsedDuration = 2_700.0,
                distance = distance,
                averageSpeed = 2.5,
                maxSpeed = 12.0,
                averageHR = 120.0 + id,
                maxHR = 150.0 + id,
                calories = 300.0,
                startLatitude = -31.0,
                startLongitude = 62.0,
            ),
        )
    }

    /** The FIT file of a session that starts at [start]: [count] waves and a heart rate. */
    fun file(start: String, count: Int, longest: Double, speed: Double): ActivityRuns {
        val epoch = LocalDateTime.parse(start).toEpochSecond(ZoneOffset.UTC)
        val seconds = (0..2_700 step 60).toList()
        return ActivityRuns(
            runs = List(count) {
                ActivityRun(it + 1, distanceMeters = longest - it, timerSeconds = longest / 5 - it)
            },
            activeSeconds = 100.0 * count,
            maxSpeed = speed,
            trackLats = listOf(-31.0, -31.01, -31.02),
            trackLons = listOf(62.0, 62.01, 62.0),
            streams = ActivityStreams(
                startEpochSeconds = epoch,
                stepSeconds = 60,
                seconds = seconds,
                heartRate = seconds.map { 100 + it / 60 },
            ),
        )
    }

    /** The row of [activity] in the day's list. */
    fun listed(activity: Activity): ActivityListItem = with(checkNotNull(activity.summaryDTO)) {
        ActivityListItem(
            activityId = checkNotNull(activity.activityId),
            activityName = activity.activityName,
            activityType = activity.activityTypeDTO,
            startTimeLocal = startTimeLocal,
            startTimeGMT = startTimeGMT,
            duration = duration,
            elapsedDuration = elapsedDuration,
            distance = distance,
            averageSpeed = averageSpeed,
            maxSpeed = maxSpeed,
            averageHR = averageHR,
            maxHR = maxHR,
            calories = calories,
        )
    }

    /** Nine waves from 08:00; the longest wave, 410 m, is here. */
    val first = SessionLoad.Ready(
        activity(1, "2031-03-05T08:00"),
        null,
        file("2031-03-05T08:00", count = 9, longest = 410.0, speed = 5.0),
    )

    /** Eight waves from 09:15, 30 min after the first; the top speed, 22.3 km/h, is here. */
    val second = SessionLoad.Ready(
        activity(2, "2031-03-05T09:15"),
        null,
        file("2031-03-05T09:15", count = 8, longest = 380.0, speed = 6.2),
    )
}
