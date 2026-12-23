// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.stats

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate

/** The days a period is compared on: [current] of the period, [previous] of the one before it. */
data class ComparableDays(val current: DateRange, val previous: DateRange)

/**
 * The days on which [range] (a week or a month) is compared with [previous], the period before it
 * (docs/health.md §2, "Comparisons use completed days"). A value that still grows or moves during
 * the day would make an unfinished day look like a fall, so only completed days count:
 *
 * - a past period: the whole of both;
 * - the running period: its days before [today] against the same weekdays of the week before, or
 *   the same first days of the month before (all of it when it has fewer);
 * - null on the first day of the period, when no day is completed yet.
 *
 * With [todayIsFinal] today counts as completed: for the values of a night, which do not change
 * any more once the watch has sent them.
 */
fun comparableDays(
    range: DateRange,
    previous: DateRange,
    today: LocalDate,
    todayIsFinal: Boolean = false,
): ComparableDays? {
    val lastCompleted = if (todayIsFinal) today else today.minusDays(1)
    val current = range.clipTo(lastCompleted) ?: return null
    if (current == range) return ComparableDays(range, previous)
    val sameDays = previous.start.plusDays(current.dayCount - 1L)
    return ComparableDays(
        current,
        DateRange(previous.start, minOf(sameDays, previous.endInclusive)),
    )
}
