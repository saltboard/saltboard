// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.SkyLight
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.parseGarminLocalDateTime
import io.github.saltboard.data.repository.JoinedSession
import io.github.saltboard.data.repository.SessionLoad
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneOffset

/*
 * The light of the style "Time of day" (docs/ux-activity-extras.md 3.2): that of the middle of the
 * activity, or of the whole outing when sessions are joined. Pure logic, unit-tested.
 */

/**
 * When a session began, in UTC and on the clock of its place, and its [seconds] with the pauses.
 */
internal data class ShareTime(
    val startUtc: LocalDateTime?,
    val startLocal: LocalDateTime?,
    val seconds: Double,
)

internal val ActivitySummary.shareTime: ShareTime
    get() = ShareTime(
        parseGarminLocalDateTime(startTimeGMT),
        startLocalDateTime,
        elapsedDuration ?: duration ?: 0.0,
    )

private val ActivityListItem.shareTime: ShareTime
    get() = ShareTime(
        parseGarminLocalDateTime(startTimeGMT),
        startLocalDateTime,
        elapsedDuration ?: duration ?: 0.0,
    )

/** The time of this session; the list of the day knows it before the session has loaded. */
internal val JoinedSession.shareTime: ShareTime?
    get() = (load as? SessionLoad.Ready)?.activity?.summaryDTO?.shareTime ?: listed?.shareTime

/** The light in the middle of [times], from the first start to the last end, at [place]. */
internal fun shareLight(times: List<ShareTime>, place: LatLon?): SceneLight = SkyLight.at(
    place?.first,
    place?.second,
    middle(times) { it.startUtc }?.toInstant(ZoneOffset.UTC),
    middle(times) { it.startLocal }?.toLocalTime(),
)

private fun middle(times: List<ShareTime>, start: (ShareTime) -> LocalDateTime?): LocalDateTime? {
    val known = times.mapNotNull { time -> start(time)?.let { it to time.seconds } }
    val from = known.minOfOrNull { it.first } ?: return null
    val to = known.maxOf { (begins, seconds) -> begins.plusSeconds(seconds.toLong()) }
    return from.plus(Duration.between(from, to).dividedBy(2))
}
