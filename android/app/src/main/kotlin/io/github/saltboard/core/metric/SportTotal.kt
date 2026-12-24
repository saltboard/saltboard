// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

/** The number and the recorded time, in seconds, of the activities of one sport. */
data class SportTotal(val group: ActivityGroup, val count: Int, val seconds: Double)

/**
 * The sports of [activities], the longest first. Trends, the chips of the activity list and its
 * month headers all count and add up through [ActivityTotals], so they name the same number and
 * time for the same sport and period.
 */
fun sportTotals(activities: List<SummaryActivity>): List<SportTotal> = activities
    .groupBy { ActivityGroup.fromTypeKey(it.typeKey) }
    .map { (group, items) ->
        val totals = ActivityTotals.of(items)
        SportTotal(group, totals.count, totals.durationS)
    }
    .sortedWith(compareByDescending<SportTotal> { it.seconds }.thenByDescending { it.count })
