// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.TextStyle
import java.time.temporal.ChronoField
import java.util.Locale

/*
 * Rewrites of date/time patterns behind [Format.withHourCycle] and the hour axis labels: pattern
 * letters outside quoted literals, hour fields and the day-period and minutes fields.
 */

/** A 12-hour field (`h`, `K`) as zero-padded 24-hour `HH`; other fields unchanged. */
internal fun toTwentyFourHour(field: String): String = if (field[0] in "hK") "HH" else field

/** A 24-hour field (`H`, `k`) as 12-hour `h`; other fields unchanged. */
internal fun toTwelveHour(field: String): String = if (field[0] in "Hk") "h" else field

/** The pattern letters of [pattern] outside quoted literals (quotes become spaces). */
internal fun unquoted(pattern: String): String {
    val out = StringBuilder()
    var quoted = false
    for (c in pattern) {
        if (c == '\'') quoted = !quoted
        out.append(if (quoted || c == '\'') ' ' else c)
    }
    return out.toString()
}

/** Replaces each run of one pattern letter outside quotes with [transform] of it. */
internal fun mapFields(pattern: String, transform: (String) -> String): String {
    val out = StringBuilder()
    var quoted = false
    var i = 0
    while (i < pattern.length) {
        val c = pattern[i]
        if (c == '\'') {
            quoted = !quoted
            out.append(c)
            i++
        } else if (!quoted && c.isLetter()) {
            var j = i
            while (j < pattern.length && pattern[j] == c) j++
            out.append(transform(pattern.substring(i, j)))
            i = j
        } else {
            out.append(c)
            i++
        }
    }
    return out.toString()
}

/** Index of the AM/PM (or day-period) field outside quotes, or -1. */
internal fun markerIndex(pattern: String): Int = unquoted(pattern).indexOfFirst {
    it in
        DAY_PERIOD
}

/** [pattern] without its day-period field and the spaces that tied it to the time. */
internal fun withoutMarker(pattern: String): String {
    val at = markerIndex(pattern)
    if (at < 0) return pattern
    var start = at
    var end = at
    while (end < pattern.length && pattern[end] == pattern[at]) end++
    if (start > 0 && pattern[start - 1].isWhitespace()) {
        while (start > 0 && pattern[start - 1].isWhitespace()) start--
    } else {
        while (end < pattern.length && pattern[end].isWhitespace()) end++
    }
    return withoutMarker(pattern.removeRange(start, end))
}

/** [pattern] without its minutes field and the separator before it (`h:mm a` -> `h a`). */
internal fun withoutMinutes(pattern: String): String {
    val at = unquoted(pattern).indexOf('m')
    if (at < 0) return pattern
    var start = at
    var end = at
    while (end < pattern.length && pattern[end] == 'm') end++
    while (start > 0 && !pattern[start - 1].isLetter() && pattern[start - 1] != '\'' &&
        !pattern[start - 1].isWhitespace()
    ) {
        start--
    }
    return pattern.removeRange(start, end)
}

/**
 * The formatter of [pattern] in [locale], in Tamil with the narrow day period (`மு.ப 7:30`): the usual
 * one (`முற்பகல்`) is wider than a time, and a pattern has no letter for the narrow one.
 */
internal fun patternFormatter(pattern: String, locale: Locale): DateTimeFormatter {
    val at = markerIndex(pattern)
    if (locale.language != "ta" || at < 0 || pattern[at] != 'a') {
        return DateTimeFormatter.ofPattern(pattern, locale)
    }
    return DateTimeFormatterBuilder()
        .appendPattern(pattern.substring(0, at))
        .appendText(ChronoField.AMPM_OF_DAY, TextStyle.NARROW)
        .appendPattern(pattern.substring(at + 1))
        .toFormatter(locale)
}

private const val DAY_PERIOD = "abB"
