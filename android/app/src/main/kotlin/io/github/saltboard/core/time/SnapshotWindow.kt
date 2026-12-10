// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.time

import java.time.LocalDate

/**
 * The comparison window of the Snapshot tab (docs/ux-snapshot-tab.md §1.1): the recent
 * days are compared with the baseline days right before them. Remembered in DataStore
 * (`snapshot_window`); [MONTHS] is the default.
 *
 * @property recentDays length of the recent window in days.
 * @property baselineDays length of the baseline window before it, in days.
 * @property recentMinDays days with a value the recent window needs to count (hero and direction).
 * @property baselineMinDays days with a value the baseline needs before any direction is shown.
 * @property timingMinNights nights the sleep-timing line needs (median times and their variation).
 */
enum class SnapshotWindow(
    val recentDays: Int,
    val baselineDays: Int,
    val recentMinDays: Int,
    val baselineMinDays: Int,
    val timingMinNights: Int,
) {
    /** Last 7 days vs the 28 before; the chart has the last 12 ISO weeks. */
    WEEKS(
        recentDays = 7,
        baselineDays = 28,
        recentMinDays = 4,
        baselineMinDays = 14,
        timingMinNights = 5,
    ),

    /** Last 30 days vs the 90 before; the chart has the last 12 calendar months. */
    MONTHS(
        recentDays = 30,
        baselineDays = 90,
        recentMinDays = 15,
        baselineMinDays = 45,
        timingMinNights = 15,
    ),
    ;

    /**
     * Recent window ending on [end] (today for sleep, yesterday for resting HR: today's is not
     * final).
     */
    fun recent(end: LocalDate): DateRange = DateRange.lastDays(end, recentDays)

    /** Baseline window: the [baselineDays] days before [recent] of the same [end]. */
    fun baseline(end: LocalDate): DateRange =
        DateRange.lastDays(recent(end).start.minusDays(1), baselineDays)

    /** Recent and baseline together, oldest day first: what the first paint loads. */
    fun span(end: LocalDate): DateRange = DateRange(baseline(end).start, end)

    /**
     * First day of the chart's 12 points: 12 ISO weeks or 12 calendar months, the current one
     * included.
     */
    fun chartStart(today: LocalDate): LocalDate = when (this) {
        WEEKS -> DateRange.isoWeek(today).start.minusWeeks(CHART_POINTS - 1L)
        MONTHS -> today.withDayOfMonth(1).minusMonths(CHART_POINTS - 1L)
    }

    /** The chart bucket (ISO week or calendar month) that contains [date]. */
    fun bucketOf(date: LocalDate): DateRange = when (this) {
        WEEKS -> DateRange.isoWeek(date)
        MONTHS -> DateRange.month(date)
    }

    companion object {
        /** Points in a Snapshot chart: 12 weeks or 12 months. */
        const val CHART_POINTS = 12

        /** The stored name, or [MONTHS] for anything unknown. */
        fun fromName(name: String?): SnapshotWindow =
            entries.firstOrNull { it.name == name } ?: MONTHS
    }
}
