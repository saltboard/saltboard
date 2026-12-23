// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.Outings
import java.time.LocalDate

/*
 * The rows of an activity list with joined sessions (docs/ux-activity-extras.md 3.6). Pure rules:
 * only what the list shows changes, the activities behind it and every total stay Garmin's.
 */

/** One row of an activity list. [first] is its newest activity: its place, and its key. */
sealed interface SessionRow {
    val first: ActivityListItem

    /** An activity on its own. */
    data class Single(override val first: ActivityListItem) : SessionRow

    /**
     * Joined sessions, standing where the newest of them stood. [parts] are those of the [ids] the
     * list knows, in the order they were recorded: one can be on a page not loaded yet, or deleted.
     */
    data class Joined(
        override val first: ActivityListItem,
        val ids: List<Long>,
        val parts: List<ActivityListItem>,
    ) : SessionRow {
        /**
         * The row as one activity with the totals of its parts, so it is shown like any other;
         * without numbers while a part is unknown, as a smaller one must never pass as the total.
         */
        val total: ActivityListItem =
            totalOf(parts, if (parts.size < ids.size) emptyList() else parts.map { it.numbers })
    }

    /**
     * Under its newest session [first]: the sessions [ids] can be joined. [breakSeconds] lies
     * between two sessions; null for more.
     */
    data class Offer(
        override val first: ActivityListItem,
        val ids: List<Long>,
        val breakSeconds: Double?,
    ) : SessionRow
}

/** [parts] in recorded order as one activity: the first one with the totals of [numbers]. */
private fun totalOf(
    parts: List<ActivityListItem>,
    numbers: List<SessionNumbers>,
): ActivityListItem {
    val totals = outingTotals(numbers)
    return parts.first().copy(
        activityName = parts.map { it.activityName }.distinct().singleOrNull(),
        duration = totals.durationSeconds,
        distance = totals.distanceMeters,
        averageSpeed = totals.averageSpeedMps,
        maxSpeed = totals.maxSpeedMps,
        averageHR = totals.averageHr,
        maxHR = totals.maxHr,
        calories = totals.calories,
    )
}

/**
 * The rows for [shown], the activities a list shows, newest first. [known] are all it has loaded:
 * a part that a filter hides still counts in its outing. Joined sessions are one row when any part
 * is shown. An offer follows the newest session of its outing; while [complete] is false, the day
 * of the oldest known activity gets none, as the next page can bring another session of it.
 */
fun sessionRows(
    shown: List<ActivityListItem>,
    known: List<ActivityListItem>,
    outings: Outings,
    complete: Boolean,
): List<SessionRow> {
    val joined = outings.joined.flatMap { group -> group.map { it to group } }.toMap()
    val offers = offersIn(shown, known, outings, complete)
    val byId by lazy { known.associateBy { it.activityId } }
    val done = mutableSetOf<List<Long>>()
    return shown.flatMap { item ->
        val group = joined[item.activityId]
        val row = when {
            group == null -> SessionRow.Single(item)

            done.add(group) -> SessionRow.Joined(
                item,
                group,
                group.mapNotNull { byId[it] }.inRecordedOrder(),
            )

            else -> null
        }
        listOfNotNull(row, offers[item.activityId])
    }
}

/** These sessions by their start; those without one last. */
fun List<ActivityListItem>.inRecordedOrder(): List<ActivityListItem> =
    sortedWith(compareBy(nullsLast()) { it.span?.start ?: it.startLocalDateTime })

/** The offers among the [known] activities, by the shown activity they stand under. */
private fun offersIn(
    shown: List<ActivityListItem>,
    known: List<ActivityListItem>,
    outings: Outings,
    complete: Boolean,
): Map<Long, SessionRow.Offer> {
    val days = known.groupBy { it.startLocalDateTime?.toLocalDate() }
    val open: LocalDate? = known.lastOrNull()?.startLocalDateTime?.toLocalDate()?.takeIf {
        !complete
    }
    val places by lazy { shown.withIndex().associate { (i, item) -> item.activityId to i } }
    return days.filterKeys { it != null && it != open }.values
        .filter { it.size > 1 }
        .flatMap { day -> day.groupBy { it.typeKey }.values }
        .flatMap { sessions ->
            outingsIn(sessions, outings).mapNotNull { outing ->
                val ids = offerOf(outing, outings).ifEmpty { return@mapNotNull null }
                val place = outing.mapNotNull { places[it] }.minOrNull() ?: return@mapNotNull null
                SessionRow.Offer(shown[place], ids, breakOf(ids, sessions))
            }
        }
        .associateBy { it.first.activityId }
}
