// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

/**
 * CLDR date skeletons the app uses (docs/ux-i18n.md 3.3), each with the fixed English pattern used
 * before the app followed the locale's own order (and still used on the JVM, where ICU is a stub).
 */
object DateSkeleton {
    /** `6 Dec`. */
    const val DAY_MONTH = "MMMd"

    /** `6 December`. */
    const val DAY_MONTH_LONG = "MMMMd"

    /** `6 Dec 2026`. */
    const val DAY_MONTH_YEAR = "yMMMd"

    /** `6 December 2026`. */
    const val DAY_MONTH_YEAR_LONG = "yMMMMd"

    /** `Sun 6 Dec`. */
    const val WEEKDAY_DAY_MONTH = "MMMEd"

    /**
     * `Sun, 6 Dec`: a day title. The same fields as [WEEKDAY_DAY_MONTH] in another order, which
     * ICU treats as the same skeleton; only the JVM fallback differs (it keeps the comma).
     */
    const val DAY_TITLE = "EMMMd"

    /** `Sun 6 Dec 2026`. */
    const val WEEKDAY_DAY_MONTH_YEAR = "yMMMEd"

    /** `Sun, 6 Dec 2026`: [DAY_TITLE] with the year (on the JVM the comma stays). */
    const val DAY_TITLE_YEAR = "yEMMMd"

    /** `Sunday 6 December`. */
    const val WEEKDAY_DAY_MONTH_LONG = "MMMMEEEEd"

    /** `Sunday, 6 Dec`: the whole date in one line of the top bar. */
    const val WHOLE_WEEKDAY_DAY_MONTH = "MMMEEEEd"

    /** `Sunday` (standalone). */
    const val WEEKDAY = "EEEE"

    /** `Sun`, and `Mon – Tue` for a range within a week. */
    const val WEEKDAY_SHORT = "E"

    /** `2026` (`2026年` in Japanese). */
    const val YEAR = "y"

    /** `Sun 6`. */
    const val WEEKDAY_DAY = "Ed"

    /** `December` (standalone month: `grudzień` in Polish, `12月` in Japanese). */
    const val MONTH = "MMMM"

    /** `Dec` (a month in a range: `Sep – Dec`). */
    const val MONTH_SHORT = "MMM"

    /** `6 Dec, 21:12` ([Format.dayMonthTime]). */
    const val DAY_MONTH_TIME_24 = "MMMdHHmm"

    /** `6 Dec, 9:12 pm` ([Format.dayMonthTime]). */
    const val DAY_MONTH_TIME_12 = "MMMdhmma"

    /** `December 2026` (standalone month: `grudzień 2026` in Polish). */
    const val MONTH_YEAR = "yMMMM"

    /** `Dec 2026`. */
    const val MONTH_YEAR_SHORT = "yMMM"

    private val FALLBACK = mapOf(
        DAY_MONTH to "d MMM",
        DAY_MONTH_LONG to "d MMMM",
        DAY_MONTH_YEAR to "d MMM yyyy",
        DAY_MONTH_YEAR_LONG to "d MMMM yyyy",
        WEEKDAY_DAY_MONTH to "EEE d MMM",
        DAY_TITLE to "EEE, d MMM",
        WEEKDAY_DAY_MONTH_YEAR to "EEE d MMM yyyy",
        DAY_TITLE_YEAR to "EEE, d MMM yyyy",
        MONTH to "LLLL",
        MONTH_SHORT to "MMM",
        WEEKDAY_DAY_MONTH_LONG to "EEEE d MMMM",
        WHOLE_WEEKDAY_DAY_MONTH to "EEEE, d MMM",
        WEEKDAY_SHORT to "EEE",
        WEEKDAY_DAY to "EEE d",
        DAY_MONTH_TIME_24 to "d MMM, HH:mm",
        DAY_MONTH_TIME_12 to "d MMM, h:mm a",
        MONTH_YEAR to "LLLL yyyy",
        MONTH_YEAR_SHORT to "MMM yyyy",
    )

    /** The fixed pattern for [skeleton] (the skeleton itself for one not listed here). */
    fun fallback(skeleton: String): String = FALLBACK[skeleton] ?: skeleton
}
