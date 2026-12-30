// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The requests of the own months: few, stable and never for a running month ([SummaryPages]). */
class SummaryPagesTest {
    private val days = (0L..800L).map { LocalDate.parse("2026-01-01").plusDays(it) }

    @Test
    fun atMostFourPagesCoverThreeYears() = days.forEach { today ->
        val pages = SummaryPages.of(today)
        val months = SummaryPages.months(today)
        assertTrue("$today: $pages", pages.size <= 4)
        assertTrue("$today", pages.all { it.dayCount <= GarminLimits.DAILY_SUMMARIES_DAYS })
        assertEquals("$today", months.endInclusive, pages.first().endInclusive)
        assertTrue("$today", !pages.last().start.isAfter(months.start))
        pages.zipWithNext().forEach { (newer, older) ->
            assertEquals("$today", newer.start.minusDays(1), older.endInclusive)
        }
        assertEquals(1, months.start.dayOfMonth)
        assertEquals("the running month is not over", 1, today.withDayOfMonth(1).dayOfMonth)
        assertTrue("$today", months.endInclusive.isBefore(today.withDayOfMonth(1)))
    }

    /** Within a month nothing is asked for twice, and a new month costs one or two requests. */
    @Test
    fun aNewMonthReadsOnlyTheNewestPage() {
        days.zipWithNext().forEach { (before, today) ->
            val new = SummaryPages.of(today) - SummaryPages.of(before).toSet()
            val limit = if (today.dayOfMonth == 1) 2 else 0
            assertTrue("$today: $new", new.size <= limit)
        }
    }

    @Test
    fun pagesOutOfUseArePrunedAndNoOther() {
        days.zipWithNext().forEach { (before, today) ->
            fun keys(day: LocalDate) =
                SummaryPages.of(day).map { "p/${it.start}/${it.endInclusive}" }.toSet()
            val leftovers = SummaryPages.leftoverKeys(today, "p").toSet()
            assertEquals("$today", emptySet<String>(), keys(today).intersect(leftovers))
            assertEquals("$today", emptySet<String>(), keys(before) - keys(today) - leftovers)
        }
    }
}
