// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.qa.QaRequest
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The days of a range are written as in a date alone, in every shipped language, on Android's real
 * ICU: `1–24 dic` in Italian, where CLDR's pattern for ranges gives `01–24 dic`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DateRangeDaysTest {
    private val first = LocalDate.of(2026, 12, 1)
    private val last = LocalDate.of(2026, 12, 24)

    private val skeletons = listOf(
        DateSkeleton.DAY_MONTH,
        DateSkeleton.DAY_MONTH_LONG,
        DateSkeleton.DAY_MONTH_YEAR,
    )

    /** Ranges in a month, over two months and over two years; no month has a zero of its own. */
    private val ranges = listOf(
        first to last,
        first to LocalDate.of(2026, 12, 7),
        LocalDate.of(2026, 11, 5) to LocalDate.of(2026, 12, 4),
        LocalDate.of(2025, 12, 9) to LocalDate.of(2026, 11, 8),
    )

    @Test
    fun aRangePadsItsDaysOnlyWhereADateDoes() {
        val wrong = AppLocale.SHIPPED.flatMap { language ->
            val locale = QaRequest.systemLocale(language)
            skeletons.filterNot { isPadded(Format.date(first, it, locale)) }.flatMap { skeleton ->
                ranges.map { (start, end) -> Format.dateRange(start, end, skeleton, locale) }
                    .filter(::isPadded)
                    .map { "$language $skeleton: $it" }
            }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test
    fun italianRangesHaveNoZero() {
        fun range(start: LocalDate, end: LocalDate, skeleton: String) =
            Format.dateRange(start, end, skeleton, Locale.ITALY).replace(SPACES, " ")
        assertEquals("1–24 dic", range(first, last, DateSkeleton.DAY_MONTH))
        assertEquals("1–24 dicembre", range(first, last, DateSkeleton.DAY_MONTH_LONG))
        assertEquals("1–24 dic 2026", range(first, last, DateSkeleton.DAY_MONTH_YEAR))
        // A zero inside a number stays.
        assertEquals(
            "10–20 dic",
            range(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 20), DateSkeleton.DAY_MONTH),
        )
    }

    /** Whether a number of [text] begins with a zero, in any digits. */
    private fun isPadded(text: String): Boolean = text.indices.any { i ->
        Character.digit(text[i], 10) == 0 &&
            text.getOrNull(i - 1)?.isDigit() != true &&
            text.getOrNull(i + 1)?.isDigit() == true
    }

    private companion object {
        /** CLDR puts thin and no-break spaces into ranges. */
        val SPACES = Regex("[\\u2009\\u202F\\u00A0]")
    }
}
