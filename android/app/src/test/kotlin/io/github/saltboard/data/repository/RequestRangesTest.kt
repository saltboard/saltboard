// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestRangesTest {
    private val today = LocalDate.parse("2026-12-03")
    private fun d(text: String) = LocalDate.parse(text)

    private fun ranges(range: DateRange) =
        DefaultGarminRepository.requestRanges(range, DefaultGarminRepository.BUCKET_DAYS, today)

    @Test
    fun currentBucketIsSplitIntoSettledDaysAndALiveTail() {
        val parts = ranges(DateRange.isoWeek(today).clipTo(today)!!)
        val last = parts.last()
        assertEquals(DateRange(today.minusDays(1), today), last)
        val settled = parts[parts.size - 2]
        assertEquals(today.minusDays(2), settled.endInclusive)
        assertEquals(settled.endInclusive.plusDays(1), last.start)
    }

    @Test
    fun pastBucketsAreWholeAndAligned() {
        val parts = ranges(DateRange(d("2026-09-01"), d("2026-09-10")))
        assertTrue(parts.all { it.dayCount == DefaultGarminRepository.BUCKET_DAYS })
        assertTrue(parts.all { it.start.toEpochDay() % DefaultGarminRepository.BUCKET_DAYS == 0L })
        // The same buckets for an overlapping range: stable cache keys.
        assertEquals(parts.first(), ranges(DateRange(d("2026-09-03"), d("2026-09-04"))).first())
    }

    @Test
    fun liveTailIsTheWholeRequestWhenTheBucketStartsLate() {
        // A bucket that starts yesterday or today is not split.
        val bucketStart = LocalDate.ofEpochDay(Math.floorDiv(today.toEpochDay(), 28L) * 28L)
        val todayStartsBucket = bucketStart.plusDays(28)
        val parts = DefaultGarminRepository.requestRanges(
            DateRange.day(todayStartsBucket),
            28,
            todayStartsBucket,
        )
        assertEquals(listOf(DateRange.day(todayStartsBucket)), parts)
    }

    @Test
    fun partsCoverTheRangeWithoutGaps() {
        val range = DateRange(d("2026-10-01"), today)
        val parts = ranges(range)
        parts.zipWithNext().forEach { (a, b) -> assertEquals(a.endInclusive.plusDays(1), b.start) }
        assertTrue(!parts.first().start.isAfter(range.start))
        assertEquals(today, parts.last().endInclusive)
        assertNull(parts.firstOrNull { it.endInclusive.isAfter(today) })
    }

    @Test
    fun closedWeekInTheCurrentBucketDoesNotFetchTheLiveTail() {
        // 23–29 Nov shares the bucket 19 Nov – 16 Dec with today (3 Dec): only its settled part is requested,
        // so no live data is used and the week shows no "Updated just now".
        val parts = ranges(DateRange(d("2026-11-23"), d("2026-11-29")))
        assertEquals(listOf(DateRange(d("2026-11-19"), d("2026-12-01"))), parts)
    }

    @Test
    fun liveDaysDoNotFetchTheSettledPartOfTheirBucket() {
        assertEquals(listOf(DateRange(today.minusDays(1), today)), ranges(DateRange.day(today)))
    }
}
