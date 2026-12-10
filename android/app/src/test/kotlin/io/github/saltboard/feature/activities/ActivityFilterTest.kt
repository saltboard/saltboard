// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.ActivityGroup
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityFilterTest {
    private fun act(id: Long, type: String, start: String?) = ActivityListItem(
        activityId = id,
        activityType = ActivityType(typeKey = type),
        startTimeLocal = start,
    )

    private val today = LocalDate.parse("2026-12-03")
    private val week = DateRange.isoWeek(LocalDate.parse("2026-11-23"))
    private val items = listOf(
        act(1, "walking", "2026-11-24 07:00:00"),
        act(2, "hiking", "2026-11-28 09:00:00"),
        act(3, "running", "2026-11-25 06:00:00"),
        act(4, "walking", "2026-11-30 07:00:00"), // next week
        act(5, "wakesurfing", "2026-11-26 17:00:00"),
    )

    @Test
    fun emptyFilterKeepsEverything() {
        val filter = ActivityFilter()
        assertTrue(filter.isEmpty)
        assertEquals(items, filter.apply(items, today))
    }

    @Test
    fun aRowWithoutAnIdIsNeverShown() {
        val broken = ActivityListItem(activityType = ActivityType(typeKey = "walking"))
        assertEquals(items, ActivityFilter().apply(items + broken, today))
        val walk = ActivityFilter(groups = setOf(ActivityGroup.Walk))
        assertEquals(listOf(1L, 2L, 4L), walk.apply(items + broken, today).map { it.activityId })
    }

    @Test
    fun weekMonthEntryPointStillBuildsAGroupAndRangeFilter() {
        val filter = ActivityFilter(group = ActivityGroup.Walk, range = week)
        assertEquals(setOf(ActivityGroup.Walk), filter.groups)
        assertEquals(ActivityPeriod.Custom(week), filter.period)
        assertEquals(week, filter.range(today))
        assertEquals(listOf(1L, 2L), filter.apply(items, today).map { it.activityId })
        assertTrue(ActivityFilter(group = null, range = null).isEmpty)
    }

    @Test
    fun groupMatchesAllTypeKeysOfTheGroup() {
        val walk = ActivityFilter(groups = setOf(ActivityGroup.Walk))
        assertEquals(listOf(1L, 2L, 4L), walk.apply(items, today).map { it.activityId })
    }

    @Test
    fun typesAndGroupsAreMultiSelectUnion() {
        val filter =
            ActivityFilter(
                groups = setOf(ActivityGroup.Run),
                types = setOf("wakesurfing", "hiking"),
            )
        assertEquals(listOf(2L, 3L, 5L), filter.apply(items, today).map { it.activityId })
        assertTrue(filter.matchesType("treadmill_running"))
        assertFalse(filter.matchesType("walking"))
    }

    @Test
    fun rangeOnly() {
        val filter = ActivityFilter(group = null, range = week)
        assertEquals(listOf(1L, 2L, 3L, 5L), filter.apply(items, today).map { it.activityId })
    }

    @Test
    fun missingStartTimeTrustsTheServerDateFilter() {
        assertTrue(
            ActivityFilter(group = null, range = week).matches(act(9, "walking", null), today),
        )
        assertFalse(
            ActivityFilter(
                groups = setOf(ActivityGroup.Run),
            ).matches(act(9, "walking", null), today),
        )
    }

    @Test
    fun togglingAndClearing() {
        val filter = ActivityFilter().toggleType(
            "wakesurfing",
        ).toggleGroup(ActivityGroup.Walk).withPeriod(ActivityPeriod.ThisYear)
        assertEquals(setOf("wakesurfing"), filter.types)
        assertEquals(setOf(ActivityGroup.Walk), filter.groups)
        assertEquals(ActivityFilter(period = ActivityPeriod.ThisYear), filter.withoutTypes())
        assertEquals(
            ActivityFilter(groups = setOf(ActivityGroup.Walk), period = ActivityPeriod.ThisYear),
            filter.toggleType("wakesurfing"),
        )
        assertTrue(filter.withoutTypes().withPeriod(null).isEmpty)
    }

    @Test
    fun periodsResolveAgainstToday() {
        assertEquals(
            DateRange(LocalDate.parse("2026-11-30"), LocalDate.parse("2026-12-06")),
            ActivityPeriod.ThisWeek.range(today),
        )
        assertEquals(
            DateRange(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31")),
            ActivityPeriod.ThisMonth.range(today),
        )
        assertEquals(
            DateRange(LocalDate.parse("2026-11-04"), today),
            ActivityPeriod.Last30Days.range(today),
        )
        assertEquals(
            DateRange(LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31")),
            ActivityPeriod.ThisYear.range(today),
        )
        assertEquals(
            DateRange(LocalDate.parse("2023-01-01"), LocalDate.parse("2023-12-31")),
            ActivityPeriod.Year(2023).range(today),
        )
    }
}
