// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.GeoPolyline
import io.github.saltboard.data.repository.JoinedSession
import io.github.saltboard.data.repository.SessionLoad
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.sin

/*
 * Joined sessions for the previews of the share image: made-up activities that go through the
 * app's own joinedShareContent, so the totals and the strip are computed as on the phone.
 */

/**
 * The share image of [case] with its map taken at the height the card has, as on the Share screen.
 */
@Composable
internal fun PreviewShareCard(
    case: PreviewCase,
    modifier: Modifier = Modifier,
    onMapHeight: (Int) -> Unit = {},
) {
    var mapHeight by remember(case) { mutableStateOf<Int?>(null) }
    val model = remember(case, mapHeight) {
        mapHeight?.let { previewModel(case, it) } ?: previewModel(case)
    }
    ShareCard(
        model,
        modifier,
        onMapHeight = {
            mapHeight = it
            onMapHeight(it)
        },
    )
}

/** One made-up session: its length and the pause after it in minutes, and what was ridden. */
private data class PreviewSession(
    val minutes: Long,
    val pauseMinutes: Long,
    val waves: Int,
    val activeSeconds: Double,
    val maxSpeedMps: Double,
    val longestMeters: Double,
)

private val SESSIONS = listOf(
    PreviewSession(52, 21, 7, 2_120.0, 6.22, 698.0),
    PreviewSession(46, 17, 6, 1_908.0, 5.94, 574.0),
    PreviewSession(55, 24, 8, 2_294.0, 6.42, 731.0),
    PreviewSession(38, 12, 5, 1_410.0, 5.72, 512.0),
    PreviewSession(41, 0, 4, 1_265.0, 5.81, 466.0),
)

/**
 * [PreviewCase.parts] sessions of the case's sport, joined; past the last of [SESSIONS] they
 * repeat.
 */
internal fun joinedContent(case: PreviewCase): ShareContent {
    var start = LocalDateTime.of(2026, 12, 5, 7, 30)
    val sessions = List(case.parts) { SESSIONS[it % SESSIONS.size] }.mapIndexed { i, session ->
        val activity = previewActivity(case.sport, session, start)
        start = start.plusMinutes(session.minutes + session.pauseMinutes)
        val runs = List(session.waves) { ActivityRun(it + 1, distanceMeters = 300.0) } +
            ActivityRun(session.waves + 1, distanceMeters = session.longestMeters)
        val fit = ActivityRuns(
            runs = runs.drop(1),
            activeSeconds = session.activeSeconds,
            maxSpeed = session.maxSpeedMps,
        )
        val details = ActivityDetails(geoPolylineDTO = GeoPolyline(polyline = lanes(i)))
        JoinedSession(SessionLoad.Ready(activity, details, fit))
    }
    return joinedShareContent(sessions).copy(deviceModel = case.deviceModel)
}

private fun previewActivity(sport: PreviewSport, session: PreviewSession, start: LocalDateTime) =
    Activity(
        activityName = sport.title,
        activityTypeDTO = ActivityType(typeKey = sport.typeKey),
        summaryDTO = ActivitySummary(
            startTimeLocal = start.format(GARMIN),
            startTimeGMT = start.format(GARMIN),
            duration = session.minutes * 57.0,
            elapsedDuration = session.minutes * 60.0,
            distance = session.minutes * 57.0 * 2.7,
            averageSpeed = 2.7,
            maxSpeed = session.maxSpeedMps,
            averageHR = 118.0 + session.waves,
            maxHR = 150.0 + session.waves,
            calories = session.minutes * 6.5,
            elevationGain = session.minutes * 1.2,
        ),
    )

/** Lanes back and forth over open water, as a boat drives them; part [i] has its own area. */
private fun lanes(i: Int): List<GeoPoint> = (0 until 6 * LANE_POINTS).map { n ->
    val lane = n / LANE_POINTS
    val along = (n % LANE_POINTS) / (LANE_POINTS - 1.0)
    val x = if (lane % 2 == 0) along else 1 - along
    GeoPoint(
        lat = 10.0 - 0.0016 * lane - 0.004 * i + 0.0006 * sin(3 * x),
        lon = 20.0 + 0.026 * x + 0.011 * i,
    )
}

private const val LANE_POINTS = 24

private val GARMIN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
