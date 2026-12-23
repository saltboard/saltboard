// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.HrvStatusShare
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.HrvSummary
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The Week/Month summary lines (docs/health.md §2): the HRV status share, the usual sleep times
 * and the 7 h count, with the minimum day and night counts of a week and a month.
 */
class TrendsSummaryLinesTest {
    private val week = DateRange.isoWeek(LocalDate.parse("2026-11-23")) // Mon 23 .. Sun 29 Nov
    private val november = DateRange.month(LocalDate.parse("2026-11-01")) // 30 days

    /** A night of [hours] ending on [date], in bed at [bed] (wall clock) the evening before. */
    private fun night(
        date: LocalDate,
        hours: Double = 7.5,
        bed: LocalTime = LocalTime.of(23, 0),
    ): DailySleep {
        val from = LocalDateTime.of(date.minusDays(1), bed)
        val to = from.plusMinutes((hours * 60).toLong())
        return DailySleep(
            calendarDate = "$date",
            sleepTimeSeconds = (hours * 3600).toInt(),
            sleepStartTimestampLocal = from.toInstant(ZoneOffset.UTC).toEpochMilli(),
            sleepEndTimestampLocal = to.toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
    }

    private fun hrvDay(date: LocalDate, status: String?) = HrvSummary(
        calendarDate = "$date",
        lastNightAvg = 45,
        weeklyAvg = 45,
        status = status,
    )

    private fun sleep(range: DateRange, nights: List<DailySleep>) =
        TrendsAggregator.sleepStats(comparison(range), nights, emptyList())

    private fun hrv(
        period: TrendsPeriod,
        range: DateRange,
        summaries: List<HrvSummary>,
        elapsed: List<LocalDate> = range.days(),
    ) = TrendsAggregator.hrvStats(period, comparison(range), elapsed, summaries, emptyList())

    /** The comparison of a closed [range]; these lines do not depend on the period before. */
    private fun comparison(range: DateRange) = PeriodComparison(
        range,
        previous = DateRange.lastDays(range.start.minusDays(1), range.dayCount),
        today = range.endInclusive.plusDays(1),
    )

    @Test
    fun aNightOfExactlySevenHoursIsNotShort() {
        val nights = listOf(
            night(week.start, hours = 7.0),
            DailySleep(calendarDate = "${week.start.plusDays(1)}", sleepTimeSeconds = 7 * 3600 - 1),
        )
        val stats = sleep(week, nights)
        assertEquals(2, stats.nights)
        assertEquals(1, stats.shortNights)
    }

    @Test
    fun weekUsualSleepTimesNeedFiveNights() {
        val beds = listOf("23:00", "23:20", "23:40", "00:00", "23:20").map { LocalTime.parse(it) }
        // Only the clock times count, so every night starts the evening before its date.
        val five = beds.mapIndexed { i, bed -> night(week.start.plusDays(i.toLong()), bed = bed) }
        val usual = sleep(week, five).usualTimes!!
        assertEquals(LocalTime.parse("23:20"), usual.start)
        assertEquals(LocalTime.parse("06:50"), usual.end)
        // Midpoints 02:45–03:45: SD ≈ 20.4 → 20 (5-minute steps).
        assertEquals(20, usual.variationMinutes)
        assertNull(sleep(week, five.take(4)).usualTimes)
        // A night without its times counts for the duration only, not for the usual times.
        val untimed = five.take(4) + five[4].copy(sleepStartTimestampLocal = null)
        assertNull(sleep(week, untimed).usualTimes)
        assertEquals(5, sleep(week, untimed).nights)
    }

    @Test
    fun monthUsualSleepTimesNeedFifteenNights() {
        val nights = november.days().map { night(it) }
        val usual = sleep(november, nights.take(15)).usualTimes!!
        assertEquals(LocalTime.parse("23:00"), usual.start)
        assertEquals(0, usual.variationMinutes)
        assertNull(sleep(november, nights.take(14)).usualTimes)
    }

    @Test
    fun weekStatusShareCountsTheLatestStatusAndNeedsFourDays() {
        val days = week.days()
        val summaries = listOf(
            hrvDay(days[0], "UNBALANCED"),
            hrvDay(days[1], "BALANCED"),
            hrvDay(days[2], "NONE"),
            hrvDay(days[3], "BALANCED"),
            hrvDay(days[4], "BALANCED"),
        )
        assertEquals(
            HrvStatusShare("BALANCED", days = 3, of = 7),
            hrv(TrendsPeriod.Week, week, summaries).statusShare,
        )
        // "NONE" is no status: three days with one are too few for a week.
        assertNull(hrv(TrendsPeriod.Week, week, summaries.take(4)).statusShare)
    }

    @Test
    fun runningWeekStatusShareCountsDaysUpToToday() {
        val elapsed = week.days().take(4)
        val summaries = elapsed.map { hrvDay(it, "LOW") }
        assertEquals(
            HrvStatusShare("LOW", days = 4, of = 4),
            hrv(TrendsPeriod.Week, week, summaries, elapsed).statusShare,
        )
    }

    @Test
    fun monthStatusShareNeedsFifteenDays() {
        val summaries = november.days().map { hrvDay(it, "BALANCED") }
        assertEquals(
            HrvStatusShare("BALANCED", days = 15, of = 30),
            hrv(TrendsPeriod.Month, november, summaries.take(15)).statusShare,
        )
        assertNull(hrv(TrendsPeriod.Month, november, summaries.take(14)).statusShare)
    }

    @Test
    fun theSummaryCarriesBothLines() {
        val summary = TrendsSamples.summary(
            TrendsPeriod.Month,
            TrendsSamples.parts(TrendsPeriod.Month, TrendsSamples.closedMonth),
        )
        assertEquals(HrvStatusShare("BALANCED", days = 30, of = 30), summary.hrv.statusShare)
        assertEquals(LocalTime.of(23, 0), summary.sleep.usualTimes!!.start)
    }

    @Test
    fun skeletonsKeepRoomOnlyForLinesThePeriodCanShowYet() {
        fun summary(period: TrendsPeriod, range: DateRange) =
            TrendsSamples.summary(period, TrendsSamples.parts(period, range))
        // The samples are outside the hot season: no room for its note (TrendsHotSeasonNoteTest).
        val sleep = CardShape.Sleep.copy(hotSeasonNote = null)
        // Four days into the week: 4 days can hold a status share, 4 nights no usual times.
        val week = summary(TrendsPeriod.Week, TrendsSamples.runningWeek)
        assertEquals(CardShape.Hrv, CardShape.Hrv.fitting(week))
        assertEquals(sleep.copy(changeSummary = false), CardShape.Sleep.fitting(week))
        // Three days into the month: neither line.
        val month = summary(TrendsPeriod.Month, TrendsSamples.runningMonth)
        assertEquals(CardShape.Hrv.copy(heroSummary = false), CardShape.Hrv.fitting(month))
        assertEquals(sleep.copy(changeSummary = false), CardShape.Sleep.fitting(month))
        // A closed period keeps both.
        val closed = summary(TrendsPeriod.Month, TrendsSamples.closedMonth)
        assertEquals(CardShape.Hrv, CardShape.Hrv.fitting(closed))
        assertEquals(sleep, CardShape.Sleep.fitting(closed))
    }
}
