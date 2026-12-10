// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.time

import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DateRangeTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun singleChunkWhenShortEnough() {
        val range = DateRange(d("2026-11-01"), d("2026-11-28"))
        assertEquals(listOf(range), range.chunked(28))
    }

    @Test
    fun chunksCoverRangeWithoutGapsOrOverlaps() {
        val range = DateRange(d("2025-12-03"), d("2026-12-02")) // 365 days
        val chunks = range.chunked(28)
        assertEquals(14, chunks.size) // 13 * 28 = 364, plus 1 day
        assertEquals(range.start, chunks.first().start)
        assertEquals(range.endInclusive, chunks.last().endInclusive)
        assertTrue(chunks.all { it.dayCount <= 28 })
        chunks.zipWithNext().forEach { (a, b) -> assertEquals(a.endInclusive.plusDays(1), b.start) }
        assertEquals(range.dayCount, chunks.sumOf { it.dayCount })
        assertEquals(1, chunks.last().dayCount)
    }

    @Test
    fun chunkAcrossMonthsAndLeapYear() {
        val range = DateRange(d("2028-02-01"), d("2028-03-31"))
        val chunks = range.chunked(31)
        assertEquals(
            listOf(
                DateRange(d("2028-02-01"), d("2028-03-02")),
                DateRange(d("2028-03-03"), d("2028-03-31")),
            ),
            chunks,
        )
    }

    @Test
    fun singleDay() {
        val range = DateRange.day(d("2026-12-01"))
        assertEquals(1, range.dayCount)
        assertEquals(listOf(range), range.chunked(1))
    }

    @Test
    fun oneDayChunks() {
        val chunks = DateRange(d("2026-12-01"), d("2026-12-03")).chunked(1)
        assertEquals(3, chunks.size)
        assertTrue(chunks.all { it.dayCount == 1 })
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidRange() {
        DateRange(d("2026-12-02"), d("2026-12-01"))
    }

    @Test
    fun isoWeekStartsOnMonday() {
        val week = DateRange.isoWeek(d("2026-12-03")) // Thursday
        assertEquals(DayOfWeek.MONDAY, week.start.dayOfWeek)
        assertEquals(d("2026-11-30"), week.start)
        assertEquals(d("2026-12-06"), week.endInclusive)
        assertEquals(DateRange.isoWeek(d("2026-12-06")), week) // Sunday belongs to the same week
    }

    @Test
    fun month() {
        assertEquals(DateRange(d("2026-02-01"), d("2026-02-28")), DateRange.month(d("2026-02-14")))
        assertEquals(31, DateRange.month(d("2026-12-31")).dayCount)
    }

    @Test
    fun clipToToday() {
        val today = d("2026-12-03")
        assertEquals(DateRange(d("2026-12-01"), today), DateRange.month(today).clipTo(today))
        assertNull(DateRange(d("2026-12-04"), d("2026-12-05")).clipTo(today))
        assertEquals(DateRange.day(today), DateRange.day(today).clipTo(today))
    }

    @Test
    fun lastDays() {
        assertEquals(
            DateRange(d("2026-11-04"), d("2026-12-01")),
            DateRange.lastDays(d("2026-12-01"), 28),
        )
    }

    @Test
    fun alignedChunksAreStableForShiftedRanges() {
        val a = DateRange(d("2026-11-05"), d("2026-12-03"))
        val b = DateRange(d("2026-11-04"), d("2026-12-02"))
        val ca = a.alignedChunks(28)
        val cb = b.alignedChunks(28)
        // Every bucket is 28 days, starts on an epoch-day multiple of 28 and the buckets cover the range.
        (ca + cb).forEach {
            assertEquals(0L, Math.floorMod(it.start.toEpochDay(), 28L))
            assertEquals(27L, it.endInclusive.toEpochDay() - it.start.toEpochDay())
        }
        assertTrue(
            !ca.first().start.isAfter(a.start) && !ca.last().endInclusive.isBefore(a.endInclusive),
        )
        // Overlapping windows share buckets (same cache keys).
        assertTrue(ca.intersect(cb.toSet()).isNotEmpty())
        assertTrue(ca.size <= 2)
    }
}
