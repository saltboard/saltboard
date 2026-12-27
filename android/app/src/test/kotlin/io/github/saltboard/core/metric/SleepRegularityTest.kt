// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.DailySleep
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SleepRegularityTest {
    private val today = LocalDate.parse("2026-12-03")

    /** Garmin's local timestamps: the wall-clock time written as if it were UTC. */
    private fun local(time: LocalDateTime) = time.toInstant(ZoneOffset.UTC).toEpochMilli()

    /** Five nights of 7 h, one per day back from [today], starting at [starts]. */
    private fun nights(starts: List<LocalTime>) = starts.mapIndexed { i, start ->
        val wake = today.minusDays(i.toLong())
        val bed = if (start.hour >= 12) wake.minusDays(1) else wake
        val from = LocalDateTime.of(bed, start)
        DailySleep(
            calendarDate = wake.toString(),
            sleepTimeSeconds = 7 * 3600,
            sleepStartTimestampLocal = local(from),
            sleepEndTimestampLocal = local(from.plusHours(7)),
        )
    }

    private val starts =
        listOf("23:30", "00:10", "23:50", "00:30", "23:40").map { LocalTime.parse(it) }

    @Test
    fun temporary408() {
        throw AssertionError("temporary proof for #408")
    }

    @Test
    fun circularMedianAndSdAcrossMidnight() {
        val minutes = starts.map { it.hour * 60 + it.minute }
        assertEquals(23 * 60 + 50, SleepRegularity.circularMedian(minutes))
        // Late evening and early morning do not average to noon.
        assertEquals(0, SleepRegularity.circularMedian(listOf(23 * 60 + 50, 10)))
        assertEquals(10.0, SleepRegularity.circularSd(listOf(23 * 60 + 50, 10)), 1e-6)
    }

    @Test
    fun usualTimesAcrossMidnight() {
        val times = SleepRegularity.usualTimes(nights(starts), minNights = 5)!!
        assertEquals(LocalTime.parse("23:50"), times.start)
        assertEquals(LocalTime.parse("06:50"), times.end)
        // Midpoints spread ±20 min: SD ≈ 21.5 → 20 (5-minute steps).
        assertEquals(20, times.variationMinutes)
    }

    @Test
    fun tooFewNightsWithBothTimesLeaveTheLineOut() {
        val all = nights(starts)
        assertNull(SleepRegularity.usualTimes(all.take(4), minNights = 5))
        // A night without its end time does not count.
        val oneWithoutEnd = all.take(4) + all[4].copy(sleepEndTimestampLocal = null)
        assertNull(SleepRegularity.usualTimes(oneWithoutEnd, minNights = 5))
        assertNull(SleepRegularity.usualTimes(emptyList(), minNights = 0))
    }

    @Test
    fun minimumNightsOfAWeekAndAMonth() {
        assertEquals(SleepRegularity.WEEK_MIN_NIGHTS, SleepRegularity.minNights(7))
        assertEquals(5, SleepRegularity.WEEK_MIN_NIGHTS)
        assertEquals(SleepRegularity.MONTH_MIN_NIGHTS, SleepRegularity.minNights(28))
        assertEquals(SleepRegularity.MONTH_MIN_NIGHTS, SleepRegularity.minNights(30))
        assertEquals(15, SleepRegularity.MONTH_MIN_NIGHTS)
    }
}
