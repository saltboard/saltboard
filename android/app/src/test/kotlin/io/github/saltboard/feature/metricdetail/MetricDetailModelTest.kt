// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.MassDirection
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.BodyBatteryEventV2
import io.github.saltboard.data.model.BodyBatteryV2
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.WeightEntry
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MetricDetailModelTest {
    private val today = LocalDate.parse("2026-12-03") // Thursday
    private val eps = 1e-9

    @Test
    fun vo2EstimatesUseGarminsIntegerForBothSports() {
        val history = HistoryData(
            primary = mapOf(today to 41.6, today.minusDays(9) to 40.4),
            secondary = mapOf(today to 45.5),
            display = mapOf(today to 41.0, today.minusDays(9) to 40.0),
            secondaryDisplay = mapOf(today to 45.0),
        )
        val running = MetricDetailMath.vo2Estimates(history, Vo2Sport.Running)
        assertEquals(listOf(today.minusDays(9), today), running.map { it.date })
        assertEquals(listOf(40, 41), running.map { it.rounded })
        val cycling = MetricDetailMath.vo2Estimates(history, Vo2Sport.Cycling).single()
        assertEquals(45, cycling.rounded) // Garmin's integer, not round(45.5)
        val noInteger = MetricDetailMath.vo2Estimates(
            HistoryData(secondary = mapOf(today to 45.5)),
            Vo2Sport.Cycling,
        )
        assertEquals(46, noInteger.single().rounded)
        assertEquals(Vo2Sport.Cycling, cycling.sport)
    }

    @Test
    fun statsIgnoreGaps() {
        val stats = MetricDetailMath.stats(listOf(50.0, null, 60.0, null, 55.0))!!
        assertEquals(50.0, stats.min, eps)
        assertEquals(55.0, stats.avg, eps)
        assertEquals(60.0, stats.max, eps)
        assertEquals(3, stats.validDays)
        assertNull(MetricDetailMath.stats(listOf(null, null)))
    }

    @Test
    fun dailySeriesHasOnePointPerDayWithGaps() {
        val data = HistoryData(primary = mapOf(today to 1.0, today.minusDays(2) to 3.0))
        val points = MetricDetailMath.series(DetailMetric.Steps, data, today, DetailRange.D7)
        assertEquals(7, points.size)
        assertEquals(today, points.last().start)
        assertEquals(1.0, points.last().value!!, eps)
        assertNull(points[5].value)
        assertEquals(3.0, points[4].value!!, eps)
        assertEquals(6, MetricDetailMath.indexOf(points, today))
    }

    @Test
    fun oneYearPlotsWeeklyMeansOfValidDays() {
        // Week of Mon 23 Nov: values on Mon and Wed only -> mean of the two (gaps excluded).
        val data = HistoryData(
            primary = mapOf(
                LocalDate.parse("2026-11-23") to 10.0,
                LocalDate.parse("2026-11-25") to 20.0,
                LocalDate.parse("2026-11-30") to 7.0,
            ),
        )
        val points = MetricDetailMath.series(DetailMetric.HeartRate, data, today, DetailRange.Y1)
        assertTrue(points.size in 53..54)
        assertTrue(points.all { it.start.dayOfWeek == DayOfWeek.MONDAY || it == points.first() })
        val week = points.first { it.start == LocalDate.parse("2026-11-23") }
        assertEquals(15.0, week.value!!, eps)
        assertEquals(LocalDate.parse("2026-11-29"), week.end)
        // The current week is clipped to the selected date.
        assertEquals(today, points.last().end)
        assertEquals(7.0, points.last().value!!, eps)
        assertNull(points[points.size - 3].value)
    }

    @Test
    fun oneYearIntensityUsesWeeklyTotals() {
        val data = HistoryData(
            primary = mapOf(
                LocalDate.parse("2026-11-23") to 30.0,
                LocalDate.parse("2026-11-24") to 50.0,
            ),
        )
        val week = MetricDetailMath.series(DetailMetric.Intensity, data, today, DetailRange.Y1)
            .first { it.start == LocalDate.parse("2026-11-23") }
        assertEquals(80.0, week.value!!, eps)
    }

    @Test
    fun baselineNeedsFourteenOfTwentyEightDays() {
        val thirteen = (1..13).associate { today.minusDays(it.toLong()) to 55.0 }
        assertNull(MetricDetailMath.baseline(thirteen, today))
        val fourteen = (1..14).associate { today.minusDays(it.toLong()) to 55.0 } + (today to 80.0)
        val baseline = MetricDetailMath.baseline(fourteen, today)!!
        assertEquals(55.0, baseline.mean, eps) // the selected day itself is excluded
        assertEquals(14, baseline.validDays)
        // Days older than 28 are not part of the baseline.
        val old = (29..60).associate { today.minusDays(it.toLong()) to 55.0 }
        assertNull(MetricDetailMath.baseline(old, today))
    }

    @Test
    fun changeVsUsualUsesMetricThreshold() {
        val baseline = Baseline(55.0, 20)
        val up = MetricDetailMath.changeVsUsual(DetailMetric.HeartRate, 60.0, baseline)!!
        assertEquals(5.0, up.delta, eps)
        assertEquals(io.github.saltboard.core.stats.Tone.Attention, up.tone)
        val same = MetricDetailMath.changeVsUsual(DetailMetric.HeartRate, 57.0, baseline)!!
        assertEquals(io.github.saltboard.core.stats.Direction.Same, same.direction)
        val steps = MetricDetailMath.changeVsUsual(
            DetailMetric.Steps,
            11_000.0,
            Baseline(10_000.0, 20),
        )!!
        assertTrue(steps.isPercent)
        assertEquals(10.0, steps.delta, eps)
    }

    @Test
    fun chunksAreAlignedNewestFirstAndClipped() {
        val window = MetricDetailMath.fetchWindow(today, DetailRange.D90)
        assertEquals(today.minusDays(89), window.start)
        val chunks = MetricDetailMath.chunks(window, 28, today)
        assertEquals(today, chunks.first().endInclusive) // clipped to today
        chunks.zipWithNext().forEach { (newer, older) ->
            assertEquals(older.endInclusive.plusDays(1), newer.start)
        }
        assertTrue(chunks.all { it.start.toEpochDay() % 28 == 0L })
        assertTrue(chunks.last().start <= window.start)
        // Same blocks for a neighbouring date: cache keys of past chunks are stable.
        val other = MetricDetailMath.chunks(
            MetricDetailMath.fetchWindow(today.minusDays(1), DetailRange.D90),
            28,
            today,
        )
        assertEquals(chunks.drop(1).toSet(), other.drop(1).toSet())
    }

    @Test
    fun shortRangeStillFetchesTheBaselineDays() {
        val window = MetricDetailMath.fetchWindow(today, DetailRange.D7)
        assertEquals(DateRange(today.minusDays(28), today), window)
    }

    @Test
    fun latestWeighInOnOrBefore() {
        val values = mapOf(
            today.minusDays(10) to 80.0,
            today.minusDays(3) to 79.5,
            today.plusDays(1) to 70.0,
        )
        assertEquals(today.minusDays(3) to 79.5, MetricDetailMath.latestOnOrBefore(values, today))
    }

    @Test
    fun dailySummariesMapping() {
        val days = listOf(
            DailySummaryV2(
                calendarDate = "2026-12-01",
                heartRate = HeartRateV2(restingValue = 52),
                movement = MovementV2(steps = GoalValueV2(value = 0.0)),
            ),
            DailySummaryV2(
                calendarDate = "2026-12-02",
                heartRate = HeartRateV2(restingValue = null),
                movement = MovementV2(steps = GoalValueV2(value = 8000.0, goal = 9000.0)),
            ),
        )
        val hr = HistoryMappers.fromDailySummaries(DetailMetric.HeartRate, days)
        assertEquals(mapOf(LocalDate.parse("2026-12-01") to 52.0), hr.primary)
        val steps = HistoryMappers.fromDailySummaries(DetailMetric.Steps, days)
        assertEquals(mapOf(LocalDate.parse("2026-12-02") to 8000.0), steps.primary) // 0 steps = not worn
        assertEquals(9000.0, steps.goal[LocalDate.parse("2026-12-02")]!!, eps)
    }

    @Test
    fun rangeLabelShowsTheResolvedDates() {
        val locale = java.util.Locale.US
        assertEquals(
            "4 Nov – 3 Dec",
            MetricDetailMath.rangeLabel(
                MetricDetailMath.window(today, DetailRange.D30),
                DetailRange.D30,
                locale = locale,
            ),
        )
        assertEquals(
            "Dec 2025 – Dec 2026",
            MetricDetailMath.rangeLabel(
                MetricDetailMath.window(today, DetailRange.Y1),
                DetailRange.Y1,
                locale = locale,
            ),
        )
        assertEquals(
            "Sep – Dec",
            MetricDetailMath.rangeLabel(
                MetricDetailMath.window(today, DetailRange.D90),
                DetailRange.D90,
                monthsOnly = true,
                locale = locale,
            ),
        )
        val newYear = MetricDetailMath.window(LocalDate.parse("2027-01-10"), DetailRange.D30)
        assertEquals(
            "12 Dec 2026 – 10 Jan 2027",
            MetricDetailMath.rangeLabel(newYear, DetailRange.D30, locale = locale),
        )
    }

    @Test
    fun levelSeriesCarriesTheLastValueToTheRangeEnd() {
        val window = MetricDetailMath.window(today, DetailRange.D30) // 4 Nov .. 3 Dec
        val values = mapOf(
            LocalDate.parse("2026-10-01") to 40.0,
            LocalDate.parse("2026-11-10") to 41.0,
            LocalDate.parse("2026-11-26") to 42.3,
        )
        val series = MetricDetailMath.levelSeries(values, window)!!
        assertEquals(listOf(6 to 41.0, 22 to 42.3), series.points)
        assertEquals(22 to 42.3, series.carryFrom)
        assertEquals(false, series.onlyCarried)
        // Nothing inside the range: the older value is carried across it.
        val empty = MetricDetailMath.levelSeries(
            mapOf(LocalDate.parse("2026-10-01") to 40.0),
            window,
        )!!
        assertTrue(empty.onlyCarried)
        assertEquals(0 to 40.0, empty.carryFrom)
        // A value on the last day needs no carry-forward; no value at all gives no series.
        assertNull(MetricDetailMath.levelSeries(mapOf(today to 42.0), window)!!.carryFrom)
        assertNull(MetricDetailMath.levelSeries(emptyMap(), window))
    }

    @Test
    fun vo2maxFetchesOneBlockBeforeTheRange() {
        val window = MetricDetailMath.fetchWindow(today, DetailRange.D90, DetailMetric.Vo2Max)
        assertEquals(
            MetricDetailMath.window(today, DetailRange.D90).start.minusDays(28),
            window.start,
        )
        assertEquals(today, window.endInclusive)
    }

    @Test
    fun dayAxisLabelsForLongRanges() {
        val all = MetricDetailMath.dayAxisLabels(
            MetricDetailMath.window(today, DetailRange.All),
            DetailRange.All,
            java.util.Locale.US,
        )
        assertEquals(listOf("2024", "2025", "2026"), all.map { it.text })
        val quarters = MetricDetailMath.dayAxisLabels(
            MetricDetailMath.window(today, DetailRange.Y1),
            DetailRange.Y1,
            java.util.Locale.US,
        )
        assertEquals(listOf("Jan", "Apr", "Jul", "Oct"), quarters.map { it.text })
    }

    @Test
    fun distanceAndWeightHistoryConvertToImperial() {
        val day = LocalDate.of(2026, 12, 1)
        val weight = MetricDetailUiState(
            DetailMetric.Weight,
            day,
            day,
            DetailRange.D30,
            history = HistoryData(primary = mapOf(day to 72.4)),
        )
        // 72.4 kg = 159.6 lb; metric is the same state.
        assertEquals(159.61, weight.inUnits(UnitSystem.Imperial).history.primary[day]!!, 0.01)
        assertSame(weight, weight.inUnits(UnitSystem.Metric))
        val distance = weight.copy(
            metric = DetailMetric.Distance,
            history = HistoryData(primary = mapOf(day to 10.0)),
        )
        assertEquals(6.214, distance.inUnits(UnitSystem.Imperial).history.primary[day]!!, 0.001)
        // Steps (and their 10,000 goal line) have no unit to convert.
        val steps = weight.copy(
            metric = DetailMetric.Steps,
            history = HistoryData(primary = mapOf(day to 9_000.0), goal = mapOf(day to 10_000.0)),
        )
        assertSame(steps, steps.inUnits(UnitSystem.Imperial))
        assertEquals(1.0, DetailMetric.Steps.displayFactor(UnitSystem.Imperial), 0.0)
    }

    // ------------------------------------------------------------ weight hero, composition (§E)

    private fun weighIn(day: String, kg: Double, fat: Double? = null, muscleKg: Double? = null) =
        WeightEntry(
            calendarDate = day,
            date = LocalDate.parse(day).atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
            weight = kg * 1000,
            bodyFat = fat,
            muscleMass = muscleKg?.times(1000),
        )

    @Test
    fun weightHeroShowsTheWeighInsOwnDateNotTheSelectedDay() {
        // Regression: the hero read "Today · Sun 6 Dec" over a weigh-in from 14 January.
        val selected = LocalDate.parse("2026-12-06")
        val weighIns = listOf(
            weighIn("2026-01-02", 90.9),
            weighIn("2026-01-14", 93.2, fat = 25.1, muscleKg = 41.6),
        )
        val hero = MetricDetailMath.heroWeighIn(weighIns, selected)!!
        assertEquals(LocalDate.parse("2026-01-14"), hero.date)
        assertEquals(93.2, hero.weight, eps)
        assertEquals(25.1, hero.bodyFatPercent!!, eps)
        assertEquals(41.6, hero.muscle!!, eps)
        assertTrue(hero.outOfDate)
        assertNotEquals(selected, hero.date)
        assertNull(MetricDetailMath.heroWeighIn(weighIns, LocalDate.parse("2025-12-31")))
        // In pounds: weight and muscle convert, body fat stays a percentage.
        val factor = DetailMetric.Weight.displayFactor(UnitSystem.Imperial)
        val pounds = MetricDetailMath.heroWeighIn(weighIns, selected, factor)!!
        assertEquals(93.2 * factor, pounds.weight, eps)
        assertEquals(41.6 * factor, pounds.muscle!!, eps)
        assertEquals(25.1, pounds.bodyFatPercent!!, eps)
    }

    @Test
    fun weightHeroLineFollowsTheWeighInAndTheSearch() {
        val found = MetricDetailMath.heroWeighIn(listOf(weighIn("2026-11-20", 80.0)), today)
        fun line(
            weighIn: HeroWeighIn?,
            search: WeighInSearchState,
            loading: Boolean = false,
            isToday: Boolean = true,
        ) = MetricDetailMath.weightHeroLine(weighIn, search, loading, isToday)

        // A weigh-in always wins, also over a search that failed for other days.
        assertEquals(WeightHeroLine.WeighIn, line(found, WeighInSearchState.Failed))
        // Not known yet: the history or the search still runs.
        assertEquals(WeightHeroLine.Loading, line(null, WeighInSearchState.Idle, loading = true))
        assertEquals(WeightHeroLine.Loading, line(null, WeighInSearchState.Searching))
        // A failure is on any day and never reads as "No weigh-ins".
        assertEquals(WeightHeroLine.Failed, line(null, WeighInSearchState.Failed))
        assertEquals(WeightHeroLine.Failed, line(null, WeighInSearchState.Failed, isToday = false))
        // "No weigh-ins in the last 5 years" counts from today only.
        assertEquals(WeightHeroLine.None, line(null, WeighInSearchState.None))
        assertEquals(WeightHeroLine.Gap, line(null, WeighInSearchState.None, isToday = false))
        // No search ran (a history chunk failed): the usual gap.
        assertEquals(WeightHeroLine.Gap, line(null, WeighInSearchState.Idle))
    }

    @Test
    fun weightHeroIsOutOfDateAfterThirtyDaysBeforeTheSelectedDay() {
        val weighIns = listOf(weighIn("2026-11-01", 80.0))
        val fresh = MetricDetailMath.heroWeighIn(weighIns, LocalDate.parse("2026-12-01"))!!
        assertFalse(fresh.outOfDate)
        val old = MetricDetailMath.heroWeighIn(weighIns, LocalDate.parse("2026-12-02"))!!
        assertTrue(old.outOfDate)
        // A placeholder weigh-in (no weight) is none.
        assertNull(
            MetricDetailMath.heroWeighIn(listOf(WeightEntry()), LocalDate.parse("2026-12-02")),
        )
    }

    @Test
    fun compositionSwitchOnlyWithBodyFatOrMuscle() {
        val day = LocalDate.parse("2026-12-01")
        val weightOnly = HistoryData(primary = mapOf(day to 80.0))
        assertTrue(MetricDetailMath.compositionMetrics(weightOnly).isEmpty())
        val withFat = weightOnly.copy(bodyFat = mapOf(day to 25.0))
        assertEquals(
            listOf(CompositionMetric.Weight, CompositionMetric.BodyFat),
            MetricDetailMath.compositionMetrics(withFat),
        )
        val full = withFat.copy(muscle = mapOf(day to 35.0), bodyWater = mapOf(day to 55.0))
        assertEquals(CompositionMetric.entries.toList(), MetricDetailMath.compositionMetrics(full))
        assertEquals(
            mapOf(day to 35.0),
            MetricDetailMath.compositionValues(full, CompositionMetric.Muscle),
        )
        assertEquals(
            mapOf(day to 55.0),
            MetricDetailMath.compositionValues(full, CompositionMetric.BodyWater),
        )
        // Body water alone is a choice too; without it the switch has no Body water button.
        assertEquals(
            listOf(CompositionMetric.Weight, CompositionMetric.BodyWater),
            MetricDetailMath.compositionMetrics(weightOnly.copy(bodyWater = mapOf(day to 55.0))),
        )
        assertFalse(CompositionMetric.BodyWater in MetricDetailMath.compositionMetrics(withFat))
    }

    /** Body water (#136): mapped from the weigh-ins, in the hero, never unit-converted. */
    @Test
    fun bodyWaterIsMappedShownInTheHeroAndStaysAPercentage() {
        val entries = listOf(
            weighIn("2026-12-01", 80.0, fat = 20.0).copy(bodyWater = 56.2),
            weighIn("2026-12-02", 80.2).copy(bodyWater = 0.0),
        )
        val history = HistoryMappers.fromWeighIns(entries)
        assertEquals(mapOf(LocalDate.parse("2026-12-01") to 56.2), history.bodyWater)
        val hero = MetricDetailMath.heroWeighIn(entries, LocalDate.parse("2026-12-01"))!!
        assertEquals(56.2, hero.bodyWaterPercent!!, eps)
        assertNull(MetricDetailMath.heroWeighIn(entries, today)!!.bodyWaterPercent)
        val pounds = history.scaled(DetailMetric.Weight.displayFactor(UnitSystem.Imperial))
        assertEquals(history.bodyWater, pounds.bodyWater)
        assertEquals(history.bodyWater + history.bodyWater, (history + history).bodyWater)
    }

    /** #135: 7D/30D bars with the sleep need line; 90D/1Y a line over the band, no need line. */
    @Test
    fun sleepChartIsBarsWithTheNeedLineOnShortRangesAndALineOnTrendRanges() {
        val history = HistoryData(primary = usual(7.0), goal = mapOf(today to 7.5))
        assertFalse(MetricDetailMath.sleepAsLine(DetailRange.D7))
        assertFalse(MetricDetailMath.sleepAsLine(DetailRange.D30))
        assertTrue(MetricDetailMath.sleepAsLine(DetailRange.D90))
        assertTrue(MetricDetailMath.sleepAsLine(DetailRange.Y1))
        assertEquals(7.5, MetricDetailMath.sleepNeedLine(history, today, DetailRange.D30)!!, eps)
        assertNull(MetricDetailMath.sleepNeedLine(history, today, DetailRange.D90))
        assertNull(MetricDetailMath.sleepNeedLine(history, today.minusDays(1), DetailRange.D7))
        // The line ranges are the ranges with the usual band.
        DetailRange.entries.filter { MetricDetailMath.sleepAsLine(it) }.forEach { range ->
            val band = MetricDetailMath.usualBand(DetailMetric.Sleep, history, today, range)
            assertTrue(band != null)
        }
    }

    @Test
    fun sleepLineTicksAreThreeWholeHoursCoveringEveryMark() {
        assertEquals(listOf(6.0, 7.0, 8.0), MetricDetailMath.sleepHourTicks(listOf(6.4, 7.0, 7.6)))
        assertEquals(listOf(5.0, 7.0, 9.0), MetricDetailMath.sleepHourTicks(listOf(5.2, 8.7)))
        assertEquals(listOf(7.0, 8.0, 9.0), MetricDetailMath.sleepHourTicks(listOf(7.0)))
        val ticks = MetricDetailMath.sleepHourTicks(listOf(3.5, 11.2, 7.0))
        assertTrue(ticks.first() <= 3.5 && ticks.last() >= 11.2)
        assertEquals(ticks.map { it.toInt().toDouble() }, ticks)
    }

    /** #48: the overnight charge is mapped per wake-up day; the switch only when one exists. */
    @Test
    fun bodyBatteryChargeIsMappedAndOffersTheSwitch() {
        fun sleep(charge: Int) = BodyBatteryEventV2("SLEEP", charge)
        fun day(date: String, events: List<BodyBatteryEventV2>?) = DailySummaryV2(
            calendarDate = date,
            bodyBattery = BodyBatteryV2(maxValue = 80, minValue = 20, activityEvents = events),
        )
        val history = HistoryMappers.fromDailySummaries(
            DetailMetric.BodyBattery,
            listOf(
                day("2026-12-01", listOf(sleep(45), BodyBatteryEventV2("NAP", 8))),
                // A sleep split in two counts whole.
                day("2026-12-02", listOf(sleep(20), sleep(15))),
                day("2026-12-03", null),
            ),
        )
        assertEquals(
            mapOf(LocalDate.parse("2026-12-01") to 45.0, LocalDate.parse("2026-12-02") to 35.0),
            history.charge,
        )
        assertEquals(BodyBatteryView.entries.toList(), MetricDetailMath.bodyBatteryViews(history))
        assertTrue(MetricDetailMath.bodyBatteryViews(history.copy(charge = emptyMap())).isEmpty())
        // Only Body Battery reads the charge.
        val steps = HistoryMappers.fromDailySummaries(
            DetailMetric.Steps,
            listOf(day("2026-12-01", listOf(sleep(45)))),
        )
        assertTrue(steps.charge.isEmpty())
    }

    @Test
    fun poundsScaleWeightAndMuscleButNotBodyFat() {
        val day = LocalDate.parse("2026-12-01")
        val kg = HistoryData(
            primary = mapOf(day to 80.0),
            bodyFat = mapOf(day to 25.0),
            muscle = mapOf(day to 35.0),
        )
        val lb = kg.scaled(2.0)
        assertEquals(160.0, lb.primary.getValue(day), eps)
        assertEquals(70.0, lb.muscle.getValue(day), eps)
        assertEquals(25.0, lb.bodyFat.getValue(day), eps)
    }

    @Test
    fun compositionChangeOnlyForThirtyDaysAndLonger() {
        val days = listOf(80L, 78L, 76L, 6L, 4L, 2L).map { today.minusDays(it) }
        val history = HistoryData(
            primary = days.associateWith { 80.0 },
            bodyFat = days.associateWith { if (it.isBefore(today.minusDays(30))) 25.0 else 23.0 },
        )
        assertNull(MetricDetailMath.compositionChange(history, today, DetailRange.D7))
        // 30D holds only the last three: not enough.
        assertNull(MetricDetailMath.compositionChange(history, today, DetailRange.D30))
        val change = MetricDetailMath.compositionChange(history, today, DetailRange.D90)!!
        assertEquals(MassDirection.DOWN, change.fatMass.direction)
        assertEquals(-1.6, change.fatMass.deltaKg, eps)
    }

    // ---------------------------------------------------------------- usual band

    /** [days] daily values ending the day before [today] (the 28-day baseline window). */
    private fun usual(value: Double, days: Int = 28) =
        (1..days).associate { today.minusDays(it.toLong()) to value }

    @Test
    fun restingHrBandIsTheUsualPlusMinusThreeOnEveryRange() {
        val history = HistoryData(primary = usual(52.0))
        DetailRange.entries.filter { it in DetailMetric.HeartRate.ranges }.forEach { range ->
            val band = MetricDetailMath.usualBand(DetailMetric.HeartRate, history, today, range)!!
            assertEquals(49.0, band.start, eps)
            assertEquals(55.0, band.endInclusive, eps)
        }
    }

    @Test
    fun noRestingHrBandBelowFourteenValidDays() {
        val history = HistoryData(primary = usual(52.0, days = 13))
        assertNull(
            MetricDetailMath.usualBand(DetailMetric.HeartRate, history, today, DetailRange.D90),
        )
    }

    @Test
    fun hrvBandIsGarminsLatestBalancedRangeOnOrBeforeTheDate() {
        val history = HistoryData(
            bandLow = mapOf(
                today.minusDays(3) to 40.0,
                today.minusDays(1) to 42.0,
                today.plusDays(1) to 50.0,
            ),
            bandHigh = mapOf(
                today.minusDays(3) to 60.0,
                today.minusDays(1) to 62.0,
                today.plusDays(1) to 70.0,
            ),
        )
        assertEquals(
            42.0..62.0,
            MetricDetailMath.usualBand(DetailMetric.Hrv, history, today, DetailRange.D7),
        )
        val empty = HistoryData(bandLow = mapOf(today to 50.0), bandHigh = mapOf(today to 50.0))
        assertNull(MetricDetailMath.usualBand(DetailMetric.Hrv, empty, today, DetailRange.D30))
    }

    @Test
    fun sleepBandIsTheUsualPlusMinusTwentyMinutesOnTrendRangesOnly() {
        val history = HistoryData(primary = usual(7.0))
        listOf(DetailRange.D90, DetailRange.Y1).forEach { range ->
            val band = MetricDetailMath.usualBand(DetailMetric.Sleep, history, today, range)!!
            assertEquals(7.0 - 20 / 60.0, band.start, eps)
            assertEquals(7.0 + 20 / 60.0, band.endInclusive, eps)
        }
        listOf(DetailRange.D7, DetailRange.D30).forEach { range ->
            assertNull(MetricDetailMath.usualBand(DetailMetric.Sleep, history, today, range))
        }
        assertNull(
            MetricDetailMath.usualBand(
                DetailMetric.Sleep,
                HistoryData(primary = usual(7.0, days = 13)),
                today,
                DetailRange.Y1,
            ),
        )
    }

    @Test
    fun vo2BandIsTheMeanOfTheEstimatesInTheRange() {
        val vo2 = mapOf(
            today.minusDays(120) to 30.0, // before 90D: left out there, inside 1Y
            today.minusDays(60) to 41.0,
            today.minusDays(10) to 43.0,
        )
        val history = HistoryData(primary = vo2)
        val d90 = MetricDetailMath.usualBand(DetailMetric.Vo2Max, history, today, DetailRange.D90)!!
        assertEquals(41.0, d90.start, eps)
        assertEquals(43.0, d90.endInclusive, eps)
        val y1 = MetricDetailMath.usualBand(DetailMetric.Vo2Max, history, today, DetailRange.Y1)!!
        assertEquals(38.0 - 1.0, y1.start, eps)
        assertEquals(38.0 + 1.0, y1.endInclusive, eps)
        listOf(DetailRange.D30, DetailRange.All).forEach { range ->
            assertNull(MetricDetailMath.usualBand(DetailMetric.Vo2Max, history, today, range))
        }
    }

    @Test
    fun vo2BandUsesTheGivenSportsEstimates() {
        val cycling = mapOf(today.minusDays(20) to 50.0, today.minusDays(5) to 52.0)
        val band = MetricDetailMath.usualBand(
            DetailMetric.Vo2Max,
            HistoryData(primary = mapOf(today to 40.0)),
            today,
            DetailRange.D90,
            vo2 = cycling,
        )!!
        assertEquals(50.0, band.start, eps)
        assertEquals(52.0, band.endInclusive, eps)
    }

    @Test
    fun weightAndTheOtherMetricsHaveNoBand() {
        val history = HistoryData(primary = usual(70.0))
        val unbanded = listOf(
            DetailMetric.Weight,
            DetailMetric.Steps,
            DetailMetric.Stress,
            DetailMetric.FitnessAge,
        )
        unbanded.forEach { metric ->
            assertNull(MetricDetailMath.usualBand(metric, history, today, DetailRange.Y1))
        }
    }
}
