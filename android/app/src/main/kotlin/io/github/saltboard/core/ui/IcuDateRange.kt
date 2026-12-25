// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.icu.text.ConstrainedFieldPosition
import android.icu.text.DateFormat
import android.icu.text.DateIntervalFormat
import android.icu.util.DateInterval
import android.icu.util.TimeZone
import java.time.LocalDate
import java.util.Locale

/**
 * The range of [Format.dateRange] by ICU; null where ICU is a stub (JVM unit tests).
 *
 * CLDR's patterns for ranges are their own, and some write the day with two digits where the date
 * alone has one: Italian `01–24 dic` next to `1 dic`. Such a day loses its zero, so that a range
 * and a date agree. A language that writes `01` in a date too, and a month in digits, keep theirs.
 */
internal fun icuDateRange(
    start: LocalDate,
    end: LocalDate,
    skeleton: String,
    locale: Locale,
): String? {
    val format = DateIntervalFormat.getInstance(skeleton, locale) ?: return null
    // Local dates as UTC midnights, formatted in UTC: no time zone can move a day.
    format.timeZone = TimeZone.getTimeZone("UTC")
    val range = format.formatToValue(DateInterval(epochMillis(start), epochMillis(end)))
        ?: return null
    val text = StringBuilder(range.toString())
    val zeros = dayStarts(range).filter { text.hasLeadingZero(it) }
    if (zeros.isNotEmpty() && !padsDays(skeleton, locale)) {
        zeros.sortedDescending().forEach { text.deleteCharAt(it) }
    }
    return text.toString()
}

/** Where the days of [range] begin. */
private fun dayStarts(range: DateIntervalFormat.FormattedDateInterval): List<Int> {
    val position = ConstrainedFieldPosition()
    position.constrainField(DateFormat.Field.DAY_OF_MONTH)
    return buildList { while (range.nextPosition(position)) add(position.start) }
}

/** Whether a single date has `01`, read from a date whose month has two digits of its own. */
private fun padsDays(skeleton: String, locale: Locale): Boolean {
    val date = Format.date(FIRST_OF_NOVEMBER, skeleton, locale)
    return date.indices.any { (it == 0 || !date[it - 1].isDigit()) && date.hasLeadingZero(it) }
}

/** Whether a zero, in the digits of any language, stands at [index] with a digit behind it. */
private fun CharSequence.hasLeadingZero(index: Int): Boolean =
    Character.digit(this[index], DECIMAL) == 0 && getOrNull(index + 1)?.isDigit() == true

private fun epochMillis(date: LocalDate): Long = date.toEpochDay() * MILLIS_PER_DAY

private val FIRST_OF_NOVEMBER = LocalDate.of(2026, 11, 1)

private const val DECIMAL = 10

private const val MILLIS_PER_DAY = 86_400_000L
