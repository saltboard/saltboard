// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.parseGarminLocalDateTime
import java.time.Duration
import java.time.LocalDateTime

/*
 * Which recorded sessions belong to one outing (docs/ux-activity-extras.md 3.5): friends take
 * turns behind the boat, so one outing is recorded as several activities. Pure rules.
 */

/** Longest break (s) after which the same sport still counts as the same outing: 60 minutes. */
const val OUTING_MAX_BREAK_S = 3_600.0

/**
 * When a session ran: its [start] in UTC, so a clock change cannot stretch a break, and its whole
 * length [elapsedSeconds] with the pauses.
 */
data class SessionSpan(val start: LocalDateTime, val elapsedSeconds: Double) {
    /** Seconds from this session's end to the start of [next]; negative when they overlap. */
    fun breakBefore(next: SessionSpan): Double =
        Duration.between(start, next.start).toMillis() / 1_000.0 - elapsedSeconds

    companion object {
        /** Null without a start or a length: Garmin leaves them out for some imported files. */
        fun of(startTimeGmt: String?, elapsedSeconds: Double?): SessionSpan? {
            val start = parseGarminLocalDateTime(startTimeGmt) ?: return null
            return elapsedSeconds?.takeIf { it > 0.0 }?.let { SessionSpan(start, it) }
        }
    }
}

val ActivityListItem.span: SessionSpan? get() = SessionSpan.of(startTimeGMT, elapsedDuration)

val ActivitySummary.span: SessionSpan? get() = SessionSpan.of(startTimeGMT, elapsedDuration)

/**
 * The [activities] of the same sport that started on the same local day as [id], itself included.
 */
fun sameSportThatDay(id: Long, activities: List<ActivityListItem>): List<ActivityListItem> {
    val opened = activities.firstOrNull { it.activityId == id } ?: return emptyList()
    val day = opened.startLocalDateTime?.toLocalDate() ?: return emptyList()
    return activities.filter {
        it.typeKey == opened.typeKey && it.startLocalDateTime?.toLocalDate() == day
    }
}

/**
 * The sessions that make one outing with [id], in the order they were recorded ([outingsIn]).
 * Empty when there is none.
 */
fun outingOf(
    id: Long,
    activities: List<ActivityListItem>,
    outings: Outings = Outings(),
): List<Long> = outingsIn(sameSportThatDay(id, activities), outings).firstOrNull {
    id in it
}.orEmpty()

/**
 * The outings among [sessions], which are of one sport and one local day, each in the order it was
 * recorded: a session belongs to the one before it when it starts at most [OUTING_MAX_BREAK_S]
 * after its end, so three in a row are one outing, unless the user keeps the two apart
 * ([Outings.apart]). None when a session has no times to compare; sessions that overlap (two
 * devices recorded the same thing) do not belong together.
 */
internal fun outingsIn(sessions: List<ActivityListItem>, outings: Outings): List<List<Long>> {
    if (sessions.size < 2) return emptyList()
    val sorted = sessions
        .map { it.activityId to (it.span ?: return emptyList()) }
        .sortedBy { (_, span) -> span.start }
    val found = mutableListOf(mutableListOf(sorted.first().first))
    sorted.zipWithNext().forEach { (session, following) ->
        val (id, span) = session
        val (nextId, next) = following
        val resumes = span.breakBefore(next) in 0.0..OUTING_MAX_BREAK_S
        if (!resumes || outings.areApart(id, nextId)) found += mutableListOf<Long>()
        found.last() += nextId
    }
    return found.filter { it.size > 1 }
}

/**
 * The sessions "Join" puts together when [outing] is offered: its own and those that any of them
 * is already joined with. Empty when they are joined already.
 */
fun offerOf(outing: List<Long>, outings: Outings): List<Long> {
    val id = outing.firstOrNull() ?: return emptyList()
    if (outings.partsOf(id).containsAll(outing)) return emptyList()
    return outings.join(outing).partsOf(id)
}

/**
 * The break (s) between the two sessions of an offer; null for more than two, whose breaks differ,
 * or without their times.
 */
fun breakOf(ids: List<Long>, activities: List<ActivityListItem>): Double? {
    val spans = activities.filter {
        it.activityId in ids
    }.mapNotNull { it.span }.sortedBy { it.start }
    if (ids.size != 2 || spans.size != 2) return null
    return spans[0].breakBefore(spans[1]).takeIf { it >= 0.0 }
}
