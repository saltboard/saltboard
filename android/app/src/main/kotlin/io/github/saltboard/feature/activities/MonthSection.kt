// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.SessionRow
import java.time.YearMonth

/*
 * Pure display logic of the Activities list (design.md 4 "Activity rows"), unit-tested on the JVM.
 */

/**
 * The rows of one calendar month, newest first. [month] is null for items without a start time;
 * [key] stays the same while newer months come before it.
 */
data class MonthSection(val month: YearMonth?, val rows: List<SessionRow>, val key: String)

/**
 * Groups newest-first rows into month sections, keeping their order. Joined sessions stand in the
 * month of their newest activity, like every row. An item without a start time can part a month in
 * two; the second part then has a [MonthSection.key] of its own.
 */
fun groupByMonth(rows: List<SessionRow>): List<MonthSection> {
    val runs = mutableListOf<Pair<YearMonth?, MutableList<SessionRow>>>()
    for (row in rows) {
        val month = row.first.startLocalDateTime?.let(YearMonth::from)
        val last = runs.lastOrNull()
        if (last != null && last.first == month) {
            last.second += row
        } else {
            runs += month to mutableListOf(row)
        }
    }
    val seen = mutableMapOf<YearMonth?, Int>()
    return runs.map { (month, inMonth) ->
        val before = seen[month] ?: 0
        seen[month] = before + 1
        MonthSection(month, inMonth, "month-$month" + if (before > 0) "-$before" else "")
    }
}
