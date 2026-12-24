// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.SessionRow
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityListItem
import java.time.YearMonth

/*
 * Pure display logic of the Activities list (design.md 4 "Activity rows"), unit-tested on the JVM.
 */

/** The rows of one calendar month, newest first. [month] is null for items without a start time. */
data class MonthSection(val month: YearMonth?, val rows: List<SessionRow>)

/**
 * Groups newest-first rows into month sections, keeping their order. Joined sessions stand in the
 * month of their newest activity, like every row.
 */
fun groupByMonth(rows: List<SessionRow>): List<MonthSection> {
    val sections = mutableListOf<MonthSection>()
    var current: YearMonth? = null
    var bucket = mutableListOf<SessionRow>()
    var started = false
    for (row in rows) {
        val month = row.first.startLocalDateTime?.let(YearMonth::from)
        if (started && month != current) {
            sections += MonthSection(current, bucket)
            bucket = mutableListOf()
        }
        current = month
        started = true
        bucket += row
    }
    if (started) sections += MonthSection(current, bucket)
    return sections
}

