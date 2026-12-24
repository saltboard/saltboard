// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import io.github.saltboard.core.metric.Vo2Year
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Format
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * The X axis of a chart over days: X is the number of days since the first day of the window.
 */

/** The X of [date] in [window] (0 = its first day). */
fun dayX(window: DateRange, date: LocalDate): Double =
    ChronoUnit.DAYS.between(window.start, date).toDouble()

/** The months that start in [window], each label at its first day. */
fun monthStartLabels(window: DateRange, locale: Locale = Format.locale()): List<ChartLabel> =
    generateSequence(window.start.withDayOfMonth(1)) { it.plusMonths(1) }
        .takeWhile { !it.isAfter(window.endInclusive) }
        .filter { it in window }
        .map { ChartLabel(dayX(window, it), it.month.getDisplayName(TextStyle.SHORT, locale)) }
        .toList()

/**
 * The years of [window], each label in the middle of its days, under its median. A year with less
 * than half its days in the window is labelled only if its text fits them.
 */
fun yearLabels(window: DateRange): List<ChartLabel> =
    (window.start.year..window.endInclusive.year).map { year ->
        val first = maxOf(LocalDate.of(year, 1, 1), window.start)
        val last = minOf(LocalDate.of(year, 12, 31), window.endInclusive)
        val from = dayX(window, first)
        val days = dayX(window, last) - from
        ChartLabel(
            x = from + days / 2,
            text = Format.digits(year.toLong()),
            room = days.takeIf { it < HALF_YEAR_DAYS },
        )
    }

/**
 * The typical values of [years] as levels of a chart over [window]; [labelled] writes each at its
 * line.
 */
fun yearLevels(
    years: List<Vo2Year>,
    window: DateRange,
    labelled: Boolean = false,
): List<ChartLevel> = years.map {
    val first = LocalDate.of(it.year, 1, 1)
    val start = maxOf(first, window.start)
    val end = minOf(first.plusYears(1), window.endInclusive)
    ChartLevel(
        dayX(window, start)..dayX(window, end),
        it.median,
        Format.decimal(it.median).takeIf { labelled },
    )
}

private const val HALF_YEAR_DAYS = 182
