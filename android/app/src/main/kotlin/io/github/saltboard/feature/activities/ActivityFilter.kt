// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The "Period" filter. Relative periods resolve against today each time they are used. */
sealed interface ActivityPeriod {
    fun range(today: LocalDate): DateRange

    data object ThisWeek : ActivityPeriod {
        override fun range(today: LocalDate) = DateRange.isoWeek(today)
    }

    data object ThisMonth : ActivityPeriod {
        override fun range(today: LocalDate) = DateRange.month(today)
    }

    data object Last30Days : ActivityPeriod {
        /** The days the period covers, today included. */
        const val DAYS = 30

        override fun range(today: LocalDate) = DateRange.lastDays(today, DAYS)
    }

    data object ThisYear : ActivityPeriod {
        override fun range(today: LocalDate) =
            DateRange(today.withDayOfYear(1), today.with(TemporalAdjusters.lastDayOfYear()))
    }

    data class Year(val year: Int) : ActivityPeriod {
        override fun range(today: LocalDate) =
            DateRange(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
    }

    /** A fixed range: picked in the custom range picker, or the week/month opened from Week/Month. */
    data class Custom(val dates: DateRange) : ActivityPeriod {
        override fun range(today: LocalDate) = dates
    }

    companion object {
        /** The quick choices of the Period sheet, in order. */
        val quick: List<ActivityPeriod> = listOf(ThisWeek, ThisMonth, Last30Days, ThisYear)
    }
}

/**
 * Filter of the Activities list: type groups and/or Garmin types (multi-select, an activity matches when its group
 * or its type is selected) and a [period]. The period's date range goes to the search endpoint
 * (`startDate`/`endDate`); types are matched on the client, because one group spans several Garmin type keys.
 *
 * Week/Month "Activities by type" opens the list with `ActivityFilter(group = …, range = …)`.
 */
data class ActivityFilter(
    val groups: Set<ActivityGroup> = emptySet(),
    val types: Set<String> = emptySet(),
    val period: ActivityPeriod? = null,
) {
    /** The Week/Month entry point: one group and a fixed range. */
    constructor(group: ActivityGroup?, range: DateRange?) :
        this(groups = setOfNotNull(group), period = range?.let { ActivityPeriod.Custom(it) })

    val hasTypes: Boolean get() = groups.isNotEmpty() || types.isNotEmpty()
    val isEmpty: Boolean get() = !hasTypes && period == null

    fun range(today: LocalDate): DateRange? = period?.range(today)

    /** True when no type is selected, or when [typeKey] or its group is. */
    fun matchesType(typeKey: String): Boolean =
        !hasTypes || typeKey in types || ActivityGroup.fromTypeKey(typeKey) in groups

    fun matches(item: ActivityListItem, today: LocalDate): Boolean {
        if (!matchesType(item.typeKey)) return false
        val range = range(today) ?: return true
        val day = item.startLocalDateTime?.toLocalDate() ?: return true // the server already filtered by date
        return day in range
    }

    /**
     * The rows of [items] to show. Rows without an id (Garmin sent none) are
     * never shown: they cannot be opened.
     */
    fun apply(
        items: List<ActivityListItem>,
        today: LocalDate,
    ): List<ActivityListItem> =
        items.filter { it.activityId > 0 && (isEmpty || matches(it, today)) }

    fun toggleGroup(group: ActivityGroup) = copy(
        groups = if (group in
            groups
        ) {
            groups - group
        } else {
            groups + group
        },
    )
    fun toggleType(type: String) = copy(types = if (type in types) types - type else types + type)
    fun withoutTypes() = copy(groups = emptySet(), types = emptySet())
    fun withPeriod(period: ActivityPeriod?) = copy(period = period)
}
