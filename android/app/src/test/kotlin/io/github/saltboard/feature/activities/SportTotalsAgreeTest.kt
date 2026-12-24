// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.IndexedActivity
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.feature.trends.TrendsAggregator
import io.github.saltboard.feature.trends.activityStats
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The chips and month headers of the activity list, the sports of Trends and its calendar name the
 * same number and time for the same sport and period: one month of made-up activities, some without
 * a duration, two of them on one day, and one of the month before.
 */
class SportTotalsAgreeTest {
    private val today = LocalDate.of(2026, 12, 24)
    private val month = DateRange.month(today)

    private fun activity(id: Long, day: String, type: String, seconds: Double?) = ActivityListItem(
        activityId = id,
        activityType = ActivityType(typeKey = type),
        startTimeLocal = "$day 08:00:00",
        duration = seconds,
    )

    private val before = activity(1, "2026-11-30", "running", 1_234.0)
    private val inMonth = listOf(
        activity(8, "2026-12-23", "lap_swimming", 4_749.4),
        activity(7, "2026-12-19", "wakesurfing", 2_412.0),
        activity(6, "2026-12-19", "wakesurfing", 2_645.7),
        activity(5, "2026-12-17", "trail_running", 2_791.0),
        activity(4, "2026-12-09", "running", null),
        activity(3, "2026-12-08", "strength_training", 3_500.0),
        activity(2, "2026-12-01", "ice_climbing", -1.0),
    )

    private val stats = TrendsAggregator.activityStats(month.days(), inMonth)

    private fun facets(filter: ActivityFilter = ActivityFilter(null, month)) = buildFacets(
        (inMonth + before).map(IndexedActivity::from),
        complete = true,
        filter = filter,
        today = today,
    )

    @Test
    fun theChipsAndTheSportsOfTrendsAgree() {
        val chips = facets().sports.associate { it.group to it.seconds }
        assertEquals(stats.byType.associate { it.group to it.seconds }, chips)
        assertEquals(stats.totalSeconds, facets().allSeconds!!, 0.0)
    }

    @Test
    fun theMonthHeaderAndTheMonthOfTrendsAgree() {
        val everything = facets(ActivityFilter()).months.getValue(YearMonth.from(today))
        assertEquals(stats.count, everything.count)
        assertEquals(stats.totalSeconds, everything.durationS, 0.0)
        ActivityGroup.entries.forEach { sport ->
            val alone = facets(ActivityFilter(sport, range = null)).months[YearMonth.from(today)]
            val total = stats.byType.firstOrNull { it.group == sport }
            assertEquals("$sport", total?.count, alone?.count)
            assertEquals("$sport", total?.seconds, alone?.durationS)
        }
    }

    /** The days of the calendar add up to the month, and each to the list of that day. */
    @Test
    fun theCalendarAndTheDaysAgree() {
        assertEquals(stats.totalSeconds, stats.secondsPerDay.filterNotNull().sum(), 1e-6)
        month.days().zip(stats.secondsPerDay).forEach { (day, seconds) ->
            val list: ActivityTotals? = facets(ActivityFilter(null, DateRange.day(day))).summary
            if (seconds == null) assertEquals(0, list!!.count)
            assertEquals("$day", seconds ?: 0.0, list!!.durationS, 0.0)
        }
        assertNull(stats.secondsPerDay[1])
    }
}
