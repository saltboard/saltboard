// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.sportTotals
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate

/** A sport that is over for now, and the day of its [last] activity. */
data class PastSport(val group: ActivityGroup, val last: LocalDate)

/**
 * The sports of a person: those of the last [CURRENT_DAYS] days, the one with the most time in them
 * first, and those without an activity in that time, the latest first.
 */
data class SportsInUse(
    val now: List<ActivityGroup> = emptyList(),
    val past: List<PastSport> = emptyList(),
) {
    companion object {
        /** Days without an activity after which a sport is over. */
        const val CURRENT_DAYS = 90

        /** The first of the last [CURRENT_DAYS] days before the end of [today]. */
        fun from(today: LocalDate): LocalDate = DateRange.lastDays(today, CURRENT_DAYS).start

        /**
         * The sports of [entries] as seen on [today]. Somebody whose every activity is older has no
         * past sports: they are the ones this person does, and a break is nothing to point at.
         */
        fun of(entries: List<IndexedActivity>, today: LocalDate): SportsInUse {
            val from = from(today)
            val latest = entries
                .mapNotNull { e ->
                    e.localDate?.let { PastSport(ActivityGroup.fromTypeKey(e.type), it) }
                }
                .groupBy { it.group }
                .map { (_, days) -> days.maxBy { it.last } }
                .sortedByDescending { it.last }
            val past = latest.filter { it.last.isBefore(from) }
            if (past.size == latest.size) return SportsInUse(now = past.map { it.group })
            val recent = entries.filter { it.localDate?.isBefore(from) == false }
            val now = sportTotals(recent.map { it.toSummaryActivity() }).map { it.group }
            return SportsInUse(now, past)
        }
    }
}
