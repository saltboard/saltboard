// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary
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

/** The [activities] of the same sport that started on the same local day as [id], itself included. */
fun sameSportThatDay(id: Long, activities: List<ActivityListItem>): List<ActivityListItem> {
    val opened = activities.firstOrNull { it.activityId == id } ?: return emptyList()
    val day = opened.startLocalDateTime?.toLocalDate() ?: return emptyList()
    return activities.filter {
        it.typeKey == opened.typeKey && it.startLocalDateTime?.toLocalDate() == day
    }
}

/**
 * The sessions that make one outing with [id], in the order they were recorded: the same sport,
 * started on the same local day, each at most [OUTING_MAX_BREAK_S] after the end of the one before,
 * so three in a row are one outing. Empty when there is none, when sessions overlap (two devices
 * recorded the same thing) or when a session of the sport has no times to compare.
 */
fun outingOf(id: Long, activities: List<ActivityListItem>): List<Long> {
    val sessions = sameSportThatDay(id, activities)
        .map { it.activityId to (it.span ?: return emptyList()) }
        .sortedBy { (_, span) -> span.start }
    val opened = sessions.indexOfFirst { it.first == id }
    if (opened < 0) return emptyList()
    fun resumesAfter(i: Int): Boolean =
        sessions[i].second.breakBefore(sessions[i + 1].second) in 0.0..OUTING_MAX_BREAK_S
    var first = opened
    while (first > 0 && resumesAfter(first - 1)) first--
    var last = opened
    while (last < sessions.lastIndex && resumesAfter(last)) last++
    return if (last == first) emptyList() else sessions.subList(first, last + 1).map { it.first }
}
