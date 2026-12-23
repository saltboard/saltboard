// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.SessionRow
import io.github.saltboard.core.metric.sessionRows
import io.github.saltboard.core.ui.Format
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.cachedActivitiesOn
import java.time.LocalDateTime

/** One row of the day's activities: an activity, or joined sessions; [id] is the newest one. */
data class ActivityRowModel(
    val id: Long,
    val name: String?,
    val typeKey: String,
    val group: ActivityGroup,
    val start: LocalDateTime?,
    val durationSeconds: Double?,
    val distanceMeters: Double?,
    val averageHr: Int?,
    /** How many joined sessions the row stands for; its numbers are then their totals. */
    val parts: Int = 1,
)

/**
 * The start of an activity row: `07:12` / `7:12 AM`, with the weekday (`Sun 7:12 AM`) when the
 * list spans several days ([showDay]); [is24Hour] comes from `is24HourClock()`.
 */
internal fun activityRowTime(start: LocalDateTime, showDay: Boolean, is24Hour: Boolean): String =
    if (showDay) {
        Format.weekdayTime(start, is24Hour)
    } else {
        Format.timeOfDay(start.toLocalTime(), is24Hour)
    }

/**
 * The rows of a day's [items], newest first like the Activities list (without a time last), with
 * joined sessions as one row. Offers to join stay on the list and in the activity detail.
 */
internal fun activityRows(items: List<ActivityListItem>, joins: Outings): List<ActivityRowModel> {
    val sorted = items.sortedByDescending { it.beginTimestamp ?: Long.MIN_VALUE }
    return sessionRows(sorted, sorted, joins, complete = true).mapNotNull { row ->
        when (row) {
            is SessionRow.Single -> activityRow(row.first)

            is SessionRow.Joined ->
                activityRow(row.total).copy(id = row.first.activityId, parts = row.parts.size)

            is SessionRow.Offer -> null
        }
    }
}

/** The [latest] activity of any day as a row; that of joined sessions when the phone knows that day. */
internal suspend fun GarminRepository.latestActivity(
    latest: ActivityListItem,
    joins: Outings,
): LatestActivity {
    val joined = joins.partsOf(latest.activityId).isNotEmpty()
    val day = latest.startLocalDateTime?.toLocalDate()
    val items = day?.takeIf { joined }?.let { cachedActivitiesOn(it) }.orEmpty()
    val row = activityRows(items, joins).firstOrNull { it.id == latest.activityId }
    return LatestActivity(row ?: activityRow(latest), day)
}

/** The row of one activity (also of the "Latest activity" fallback). */
internal fun activityRow(item: ActivityListItem) = ActivityRowModel(
    id = item.activityId,
    name = item.activityName?.takeIf { it.isNotBlank() },
    typeKey = item.typeKey,
    group = ActivityGroup.fromTypeKey(item.typeKey),
    start = item.startLocalDateTime,
    durationSeconds = item.duration,
    distanceMeters = item.distance?.takeIf { it > 0.0 },
    averageHr = item.averageHR?.toInt()?.takeIf { it > 0 },
)
