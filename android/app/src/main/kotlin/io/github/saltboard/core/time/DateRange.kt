// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.time

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * An inclusive range of calendar dates (local `calendarDate`, as Garmin uses them).
 */
data class DateRange(val start: LocalDate, val endInclusive: LocalDate) {
    init {
        require(!endInclusive.isBefore(start)) {
            "endInclusive ($endInclusive) is before start ($start)"
        }
    }

    /** Number of days in the range, both ends included. */
    val dayCount: Int get() = (ChronoUnit.DAYS.between(start, endInclusive) + 1).toInt()

    operator fun contains(date: LocalDate): Boolean =
        !date.isBefore(start) && !date.isAfter(endInclusive)

    fun days(): List<LocalDate> = (0 until dayCount).map { start.plusDays(it.toLong()) }

    /**
     * Fixed buckets of [size] days aligned to epoch days (independent of this range) that together
     * cover it. Overlapping ranges therefore share the same buckets, and the same cache keys.
     */
    fun alignedChunks(size: Int): List<DateRange> {
        require(size > 0) { "size must be positive" }
        val bucket = size.toLong()
        val chunks = mutableListOf<DateRange>()
        var s = LocalDate.ofEpochDay(Math.floorDiv(start.toEpochDay(), bucket) * bucket)
        while (!s.isAfter(endInclusive)) {
            chunks += DateRange(s, s.plusDays(bucket - 1))
            s = s.plusDays(bucket)
        }
        return chunks
    }

    fun chunked(maxDays: Int): List<DateRange> {
        require(maxDays > 0) { "maxDays must be positive" }
        val chunks = mutableListOf<DateRange>()
        var chunkStart = start
        while (!chunkStart.isAfter(endInclusive)) {
            val candidateEnd = chunkStart.plusDays((maxDays - 1).toLong())
            val chunkEnd = if (candidateEnd.isAfter(endInclusive)) endInclusive else candidateEnd
            chunks += DateRange(chunkStart, chunkEnd)
            chunkStart = chunkEnd.plusDays(1)
        }
        return chunks
    }

    /** Same range clipped so that it does not extend past [max] (e.g. today). Null if fully after it. */
    fun clipTo(max: LocalDate): DateRange? = when {
        start.isAfter(max) -> null
        endInclusive.isAfter(max) -> DateRange(start, max)
        else -> this
    }

    override fun toString(): String = "$start..$endInclusive"

    companion object {
        fun day(date: LocalDate) = DateRange(date, date)

        /** ISO week (Monday to Sunday) containing [date]. */
        fun isoWeek(date: LocalDate): DateRange {
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return DateRange(monday, monday.plusDays(6))
        }

        /** Calendar month containing [date]. */
        fun month(date: LocalDate): DateRange =
            DateRange(date.withDayOfMonth(1), date.with(TemporalAdjusters.lastDayOfMonth()))

        /** The [days] days ending at [end], both ends included. */
        fun lastDays(end: LocalDate, days: Int): DateRange =
            DateRange(end.minusDays((days - 1).toLong()), end)
    }
}
