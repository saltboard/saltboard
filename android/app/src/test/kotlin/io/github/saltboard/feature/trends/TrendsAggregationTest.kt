// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.ActivityGroup
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.BodyBatteryEventV2
import io.github.saltboard.data.model.BodyBatteryV2
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.HrvBaseline
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.IntensityMinutesV2
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.Part
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrendsAggregationTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val eps = 1e-9

    private fun day(
        date: String,
        steps: Double? = null,
        distance: Double? = null,
        rhr: Int? = null,
        moderate: Int? = null,
        vigorous: Int? = null,
        bbHigh: Int? = null,
        bbLow: Int? = null,
        charge: Int? = null,
    ) = DailySummaryV2(
        calendarDate = date,
        movement = MovementV2(
            steps = GoalValueV2(value = steps, goal = 10_000.0, distanceInMeters = distance),
        ),
        heartRate = HeartRateV2(restingValue = rhr),
        intensityMinutes = if (moderate == null &&
            vigorous == null
        ) {
            null
        } else {
            IntensityMinutesV2(goal = 150, moderate = moderate, vigorous = vigorous)
        },
        bodyBattery = BodyBatteryV2(
            maxValue = bbHigh,
            minValue = bbLow,
            activityEvents = charge?.let { listOf(BodyBatteryEventV2("SLEEP", it)) },
        ),
    )

    private fun snapshot(
        range: DateRange,
        days: List<DailySummaryV2> = emptyList(),
        sleep: List<DailySleep> = emptyList(),
        hrv: List<HrvSummary> = emptyList(),
        activities: List<ActivityListItem> = emptyList(),
        maxMet: List<MaxMetDay> = emptyList(),
        weights: List<WeightEntry> = emptyList(),
        before: WeightEntry? = null,
    ) = PeriodParts(
        range = range,
        days = Part.Loaded(days),
        sleep = Part.Loaded(sleep),
        hrv = Part.Loaded(hrv),
        activities = Part.Loaded(activities),
        maxMetrics = Part.Loaded(maxMet),
        weight = Part.Loaded(WeightHistory(weights, before)),
    )

    private val unavailable = Part.Failed(GarminException.Network(java.io.IOException("none")))

    /** A period whose parts all failed: nothing to compare with. */
    private fun unavailable(range: DateRange) = PeriodParts(
        range,
        unavailable,
        unavailable,
        unavailable,
        unavailable,
        unavailable,
        unavailable,
    )

    /**
     * The summary of a page whose parts have all arrived; a null [previous] or [baselineDays] did
     * not load.
     */
    private fun summarize(
        period: TrendsPeriod,
        current: PeriodParts,
        previous: PeriodParts?,
        baselineDays: List<DailySummaryV2>?,
        today: LocalDate,
    ) = TrendsAggregator.summarize(
        period,
        TrendsParts(
            current = current,
            previous = previous ?: unavailable(period.previous(current.range)),
            baseline = baselineDays?.let { Part.Loaded(it) } ?: unavailable,
            fitnessAge = Part.Loaded(null),
        ),
        today,
    )

    private val week = DateRange.isoWeek(d("2026-11-23")) // Mon 23 .. Sun 29 Nov
    private val prevWeek = DateRange.isoWeek(d("2026-11-16"))
    private val afterWeek = d("2026-12-03")

    // ------------------------------------------------------------ TrendMath

    @Test
    fun meanAndSumSkipMissingValues() {
        assertEquals(15.0, TrendMath.mean(listOf(10.0, null, 20.0))!!, eps)
        assertEquals(30.0, TrendMath.sum(listOf(10.0, null, 20.0))!!, eps)
        assertNull(TrendMath.mean(listOf(null, null)))
        assertNull(TrendMath.sum(emptyList()))
    }

    @Test
    fun baselineNeedsFourteenValidDays() {
        val thirteen = List(13) { 50.0 } + List(15) { null }
        assertNull(TrendMath.baseline(thirteen))
        val fourteen = List(14) { 50.0 } + List(14) { null }
        assertEquals(50.0, TrendMath.baseline(fourteen)!!, eps)
    }

    @Test
    fun changeWithinThresholdIsAboutTheSameAndUncolored() {
        val c = TrendMath.change(58.0, 56.0, 3.0, Polarity.LowerIsBetter)!!
        assertEquals(Direction.Same, c.direction)
        assertEquals(Tone.Neutral, c.tone)
        assertEquals(2.0, c.delta, eps)
    }

    @Test
    fun changeToneFollowsPolarity() {
        val rhrUp = TrendMath.change(60.0, 55.0, 3.0, Polarity.LowerIsBetter)!!
        assertEquals(Direction.Up, rhrUp.direction)
        assertEquals(Tone.Attention, rhrUp.tone)
        val rhrDown = TrendMath.change(50.0, 55.0, 3.0, Polarity.LowerIsBetter)!!
        assertEquals(Tone.Good, rhrDown.tone)
        val weight = TrendMath.change(80.0, 78.0, 0.1, Polarity.Neutral)!!
        assertEquals(Direction.Up, weight.direction)
        assertEquals(Tone.Neutral, weight.tone)
    }

    @Test
    fun percentChange() {
        val c = TrendMath.change(
            11_000.0,
            10_000.0,
            10.0,
            Polarity.HigherIsBetter,
            percent = true,
        )!!
        assertEquals(10.0, c.delta, eps)
        assertEquals(Direction.Up, c.direction)
        assertEquals(Tone.Good, c.tone)
        assertTrue(c.isPercent)
        assertNull(TrendMath.change(1.0, 0.0, 10.0, Polarity.HigherIsBetter, percent = true))
        assertNull(TrendMath.change(null, 5.0, 1.0, Polarity.HigherIsBetter))
    }

    @Test
    fun heatLevels() {
        assertNull(TrendMath.heatLevel(null, 10_000.0))
        assertEquals(0, TrendMath.heatLevel(1_000.0, 10_000.0))
        assertEquals(2, TrendMath.heatLevel(6_000.0, 10_000.0))
        assertEquals(3, TrendMath.heatLevel(9_999.0, 10_000.0))
        assertEquals(4, TrendMath.heatLevel(12_000.0, 10_000.0))
    }

    @Test
    fun perWeekAverage() {
        assertEquals(150.0, TrendsAggregator.perWeekAverage(600.0, 28)!!, eps)
        assertNull(TrendsAggregator.perWeekAverage(null, 28))
        assertNull(TrendsAggregator.perWeekAverage(100.0, 0))
    }

    // ------------------------------------------------------------ week summary

    @Test
    fun weekStepsAverageSkipsUnwornDaysAndTotalsMatch() {
        val current = snapshot(
            week,
            days = listOf(
                day("2026-11-23", steps = 8_000.0),
                day("2026-11-24", steps = 0.0), // not worn -> no data
                day("2026-11-25", steps = 12_000.0),
            ),
        )
        val previous =
            snapshot(
                prevWeek,
                days = listOf(
                    day("2026-11-16", steps = 5_000.0),
                    day("2026-11-17", steps = 5_000.0),
                ),
            )
        val s = summarize(TrendsPeriod.Week, current, previous, null, afterWeek)

        assertEquals(7, s.days.size)
        assertEquals(10_000.0, s.steps.dailyAverage!!, eps)
        assertEquals(20_000.0, s.steps.total!!, eps)
        assertEquals(2, s.steps.validDays)
        assertEquals(1, s.steps.daysAtGoal)
        assertNull(s.steps.perDay[1])
        val change = s.steps.change!!
        assertEquals(100.0, change.delta, eps)
        assertEquals(Tone.Good, change.tone)
        assertNull(s.steps.baseline) // no baseline data
        assertTrue(s.isComplete)
    }

    @Test
    fun weekRestingHrMeanChangeAndBaseline() {
        val current =
            snapshot(week, days = listOf(day("2026-11-23", rhr = 60), day("2026-11-24", rhr = 62)))
        val previous =
            snapshot(
                prevWeek,
                days = listOf(day("2026-11-16", rhr = 55), day("2026-11-17", rhr = 57)),
            )
        val baseline = (1..20).map { day(week.start.minusDays(it.toLong()).toString(), rhr = 56) }
        val s = summarize(
            TrendsPeriod.Week,
            current,
            previous,
            baseline,
            afterWeek,
        )

        assertEquals(61.0, s.restingHr.mean!!, eps)
        assertEquals(5.0, s.restingHr.change!!.delta, eps)
        assertEquals(Tone.Attention, s.restingHr.change!!.tone)
        assertEquals(56.0, s.restingHr.baseline!!, eps)
        assertEquals(Direction.Up, s.restingHr.changeVsBaseline!!.direction)
    }

    @Test
    fun intensityMinutesCountVigorousDoubleAndWeekReachesGoal() {
        val current = snapshot(
            week,
            days = listOf(
                day("2026-11-23", moderate = 30, vigorous = 20),
                day("2026-11-25", moderate = 40, vigorous = 0),
            ),
        )
        val s = summarize(TrendsPeriod.Week, current, null, null, afterWeek)
        assertEquals(110.0, s.intensity.total!!, eps)
        assertEquals(150, s.intensity.weeklyGoal)
        assertTrue(s.insights.none { it is TrendInsight.IntensityGoalReached })

        val more = snapshot(week, days = listOf(day("2026-11-23", moderate = 100, vigorous = 30)))
        val s2 = summarize(TrendsPeriod.Week, more, null, null, afterWeek)
        assertTrue(s2.insights.any { it is TrendInsight.IntensityGoalReached })
    }

    @Test
    fun intensityToGoOnlyFromThursdayOfTheCurrentWeek() {
        val current = snapshot(week, days = listOf(day("2026-11-23", moderate = 20)))
        val thursday = summarize(
            TrendsPeriod.Week,
            current,
            null,
            null,
            d("2026-11-26"),
        )
        val toGo = thursday.insights.filterIsInstance<TrendInsight.IntensityToGo>().single()
        assertEquals(130, toGo.minutesToGo)
        assertFalse(thursday.isComplete)

        val tuesday = summarize(
            TrendsPeriod.Week,
            current,
            null,
            null,
            d("2026-11-24"),
        )
        assertTrue(tuesday.insights.none { it is TrendInsight.IntensityToGo })
    }

    @Test
    fun runningWeekDoesNotCompareIntensityTotal() {
        val current = snapshot(week, days = listOf(day("2026-11-23", moderate = 20)))
        val previous = snapshot(prevWeek, days = listOf(day("2026-11-16", moderate = 200)))
        val s = summarize(
            TrendsPeriod.Week,
            current,
            previous,
            null,
            d("2026-11-24"),
        )
        assertNull(s.intensity.change)
    }

    @Test
    fun sleepShortNightsAndInsight() {
        fun night(date: String, hours: Double, score: Int?) = DailySleep(
            calendarDate = date,
            sleepTimeSeconds = (hours * 3600).toInt(),
            sleepScores = score?.let {
                io.github.saltboard.data.model.SleepScores(
                    overall = io.github.saltboard.data.model.SleepScore(value = it),
                )
            },
        )
        val nights = listOf(
            night("2026-11-23", 6.0, 60),
            night("2026-11-24", 6.5, 70),
            night("2026-11-25", 5.5, null),
            night("2026-11-26", 8.0, 85),
            DailySleep(calendarDate = "2026-11-27", sleepTimeSeconds = 0), // no data
        )
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, sleep = nights),
            null,
            null,
            afterWeek,
        )
        assertEquals(4, s.sleep.nights)
        assertEquals(3, s.sleep.shortNights)
        assertEquals(6.5 * 3600, s.sleep.meanDurationSeconds!!, eps)
        assertEquals(215.0 / 3, s.sleep.meanScore!!, eps)
        assertNull(s.sleep.durationPerNight[4])
        assertTrue(s.insights.any { it is TrendInsight.ShortNights })
    }

    @Test
    fun hrvUsesLatestStatusAndBand() {
        val hrv = listOf(
            HrvSummary(
                calendarDate = "2026-11-23",
                lastNightAvg = 40,
                weeklyAvg = 44,
                status = "BALANCED",
                baseline = HrvBaseline(balancedLow = 40, balancedUpper = 56),
            ),
            HrvSummary(
                calendarDate = "2026-11-25",
                lastNightAvg = 50,
                weeklyAvg = 46,
                status = "UNBALANCED",
                baseline = HrvBaseline(balancedLow = 41, balancedUpper = 57),
            ),
        )
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, hrv = hrv),
            null,
            null,
            afterWeek,
        )
        assertEquals(45.0, s.hrv.mean!!, eps)
        assertEquals(46, s.hrv.latestWeeklyAverage)
        assertEquals("UNBALANCED", s.hrv.latestStatus)
        assertEquals(41.0, s.hrv.bandLow[2]!!, eps)
        assertNull(s.hrv.bandLow[1])
    }

    @Test
    fun bodyBatteryMeans() {
        val days =
            listOf(
                day("2026-11-23", bbHigh = 80, bbLow = 10),
                day("2026-11-24", bbHigh = 90, bbLow = 20),
            )
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, days = days),
            null,
            null,
            afterWeek,
        )
        assertEquals(85.0, s.bodyBattery.meanHigh!!, eps)
        assertEquals(15.0, s.bodyBattery.meanLow!!, eps)
    }

    @Test
    fun activitiesGroupedByTypeSortedByTime() {
        fun act(id: Long, type: String, seconds: Double, start: String) = ActivityListItem(
            activityId = id,
            activityType = ActivityType(typeKey = type),
            duration = seconds,
            startTimeLocal = start,
        )
        val acts = listOf(
            act(1, "wakesurfing", 300.0, "2026-11-23 17:00:00"),
            act(2, "wakesurfing", 300.0, "2026-11-23 17:10:00"),
            act(3, "running", 2400.0, "2026-11-25 06:00:00"),
        )
        val prev = listOf(act(4, "running", 1500.0, "2026-11-17 06:00:00"))
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, activities = acts),
            snapshot(prevWeek, activities = prev),
            null,
            afterWeek,
        )
        assertEquals(3, s.activities.count)
        assertEquals(3000.0, s.activities.totalSeconds, eps)
        assertEquals(
            listOf(ActivityGroup.Run, ActivityGroup.WaterSports),
            s.activities.byType.map {
                it.group
            },
        )
        assertEquals(2, s.activities.byType[1].count)
        assertEquals(setOf(d("2026-11-23"), d("2026-11-25")), s.activities.activeDays)
        assertEquals(100.0, s.activities.timeChange!!.delta, eps)
    }

    @Test
    fun vo2MaxLatestAndChangeVsPreviousPeriod() {
        fun vo2(date: String, v: Double) =
            MaxMetDay(generic = MaxMetValue(calendarDate = date, vo2MaxPreciseValue = v))
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, maxMet = listOf(vo2("2026-11-24", 42.3))),
            snapshot(prevWeek, maxMet = listOf(vo2("2026-11-17", 41.0))),
            null,
            afterWeek,
        )
        val v = s.vo2max!!
        assertEquals(42.3, v.latest, eps)
        assertEquals(1.3, v.change!!.delta, 1e-6)
        assertEquals(Tone.Good, v.change!!.tone)
        assertTrue(s.insights.any { it is TrendInsight.Vo2MaxUp })
    }

    /**
     * #48: the average overnight charge of the nights with one (a night without one is missing,
     * not 0) and its change against the previous period, ± 10.
     */
    @Test
    fun bodyBatteryOvernightChargeAveragesItsNightsAndComparesWithThePreviousPeriod() {
        val days = week.days().mapIndexed { i, date ->
            day("$date", bbHigh = 80, bbLow = 20, charge = if (i < 4) 50 + 2 * i else null)
        }
        val previous = prevWeek.days().map { day("$it", bbHigh = 80, bbLow = 20, charge = 40) }
        val bb = summarize(
            TrendsPeriod.Week,
            snapshot(week, days),
            snapshot(prevWeek, previous),
            null,
            afterWeek,
        ).bodyBattery
        assertEquals(53.0, bb.meanCharge!!, eps)
        assertEquals(listOf(50.0, 52.0, 54.0, 56.0, null, null, null), bb.chargePerDay)
        assertEquals(Direction.Up, bb.chargeChange!!.direction)
        assertEquals(13.0, bb.chargeChange!!.delta, eps)
        assertFalse(bb.chargeChangePending)
        // Within ± 10: about the same.
        val close = prevWeek.days().map { day("$it", bbHigh = 80, bbLow = 20, charge = 47) }
        val same = summarize(
            TrendsPeriod.Week,
            snapshot(week, days),
            snapshot(prevWeek, close),
            null,
            afterWeek,
        ).bodyBattery.chargeChange!!
        assertEquals(Direction.Same, same.direction)
        // A watch without sleep events: no charge line at all.
        val none = summarize(
            TrendsPeriod.Week,
            snapshot(week, week.days().map { day("$it", bbHigh = 80, bbLow = 20) }),
            snapshot(prevWeek, previous),
            null,
            afterWeek,
        ).bodyBattery
        assertNull(none.meanCharge)
        assertNull(none.chargeChange)
    }

    @Test
    fun bodyBatteryChargeChangeWaitsForThePreviousPeriod() {
        val days = week.days().map { day("$it", bbHigh = 80, bbLow = 20, charge = 50) }
        val parts = TrendsParts(
            current = snapshot(week, days),
            previous = PeriodParts(prevWeek),
            baseline = Part.Loaded(emptyList()),
            fitnessAge = Part.Loaded(null),
        )
        val bb = TrendsAggregator.summarize(TrendsPeriod.Week, parts, afterWeek).bodyBattery
        assertTrue(bb.chargeChangePending)
        assertNull(bb.chargeChange)
    }

    /**
     * #143: a period without weigh-ins shows the latest one before it, from the period's weight
     * request or the backwards search; a period with weigh-ins never does.
     */
    @Test
    fun aPeriodWithoutWeighInsShowsTheLatestEarlierOne() {
        fun weighIn(day: String, kg: Double, fat: Double? = null) =
            WeightEntry(calendarDate = day, date = 1L, weight = kg * 1000, bodyFat = fat)
        fun parts(
            current: PeriodParts,
            search: Part<WeightEntry?>? = null,
        ) = TrendsParts(
            current = current,
            previous = snapshot(prevWeek),
            baseline = Part.Loaded(emptyList()),
            fitnessAge = Part.Loaded(null),
            weighInSearch = search,
        )
        // Garmin's previousDateWeight names one 20 days before.
        val recent = TrendsAggregator.summarize(
            TrendsPeriod.Week,
            parts(snapshot(week, before = weighIn("2026-11-03", 81.2, fat = 21.0))),
            afterWeek,
        )
        assertNull(recent.weight)
        val shown = recent.earlierWeighIn!!
        assertEquals(d("2026-11-03"), shown.date)
        assertEquals(81.2, shown.kg, eps)
        assertEquals(21.0, shown.bodyFat!!, eps)
        assertFalse(shown.outOfDate)
        // Months old: from the search, out of date.
        val search = Part.Loaded<WeightEntry?>(weighIn("2026-03-14", 83.0, fat = 0.0))
        val old = TrendsAggregator.summarize(
            TrendsPeriod.Week,
            parts(snapshot(week), search),
            afterWeek,
        ).earlierWeighIn!!
        assertEquals(d("2026-03-14"), old.date)
        assertTrue(old.outOfDate)
        assertNull(old.bodyFat)
        // Nothing yet, nothing found, or a failed search: no card.
        val waiting = parts(snapshot(week))
        assertNull(TrendsAggregator.summarize(TrendsPeriod.Week, waiting, afterWeek).earlierWeighIn)
        assertTrue(waiting.needsWeighInSearch)
        val none = parts(snapshot(week), Part.Loaded(null))
        assertNull(TrendsAggregator.summarize(TrendsPeriod.Week, none, afterWeek).earlierWeighIn)
        assertFalse(none.needsWeighInSearch)
        val failed = parts(snapshot(week), unavailable)
        assertNull(TrendsAggregator.summarize(TrendsPeriod.Week, failed, afterWeek).earlierWeighIn)
        assertTrue(failed.needsWeighInSearch)
        // A period with weigh-ins: its own card, no search.
        val own = parts(snapshot(week, weights = listOf(weighIn("2026-11-25", 80.0))), search)
        val ownSummary = TrendsAggregator.summarize(TrendsPeriod.Week, own, afterWeek)
        assertEquals(80.0, ownSummary.weight!!.latestKg, eps)
        assertNull(ownSummary.earlierWeighIn)
        assertFalse(own.needsWeighInSearch)
        assertFalse(parts(snapshot(week, before = weighIn("2026-11-03", 81.2))).needsWeighInSearch)
    }

    @Test
    fun weightIsNeutralAndUsesKg() {
        val weights = listOf(
            WeightEntry(date = 1L, weight = 80_000.0),
            WeightEntry(date = 2L, weight = 79_000.0),
        )
        val previous = listOf(WeightEntry(calendarDate = "2026-11-10", weight = 80_000.0))
        val w = TrendsAggregator.weightStats(weights, previous)!!
        assertEquals(79.0, w.latestKg, eps)
        assertEquals(79.5, w.meanKg, eps)
        assertEquals(-1.0, w.change!!.delta, eps)
        assertEquals(Tone.Neutral, w.change!!.tone)
        assertEquals(d("2026-11-10"), w.referenceDate)
        assertNull(TrendsAggregator.weightStats(emptyList(), emptyList()))
    }

    @Test
    fun weightBodyFatZeroIsNoValue() {
        // Regression (weigh-ins): a scale without body fat sends 0, which showed "0%".
        val noFat = listOf(WeightEntry(date = 1L, weight = 80_000.0, bodyFat = 0.0))
        assertNull(TrendsAggregator.weightStats(noFat, emptyList())!!.latestBodyFat)
        val fat = listOf(WeightEntry(date = 1L, weight = 80_000.0, bodyFat = 21.5))
        assertEquals(21.5, TrendsAggregator.weightStats(fat, emptyList())!!.latestBodyFat!!, eps)
    }

    @Test
    fun weightChangeNeverFallsBackToThePeriodsFirstWeighIn() {
        // Regression (weigh-ins): without a previous weigh-in the line silently compared with the
        // period's own first weigh-in.
        val weights = listOf(
            WeightEntry(date = 1L, weight = 80_000.0),
            WeightEntry(date = 2L, weight = 79_000.0),
        )
        val none = TrendsAggregator.weightStats(weights, emptyList())!!
        assertNull(none.change)
        assertNull(none.referenceDate)

        // The previous period is empty: compare with Garmin's previousDateWeight and name its day.
        val before = WeightEntry(calendarDate = "2026-09-01", date = 0L, weight = 81_000.0)
        val vsBefore = TrendsAggregator.weightStats(weights, emptyList(), before)!!
        assertEquals(-2.0, vsBefore.change!!.delta, eps)
        assertEquals(d("2026-09-01"), vsBefore.referenceDate)

        // The previous period's last weigh-in wins over the older one.
        val previous = listOf(WeightEntry(calendarDate = "2026-11-20", weight = 79_500.0))
        val vsPrevious = TrendsAggregator.weightStats(weights, previous, before)!!
        assertEquals(-0.5, vsPrevious.change!!.delta, eps)
        assertEquals(d("2026-11-20"), vsPrevious.referenceDate)
    }

    @Test
    fun weekUsesTheWeighInBeforeThePeriod() {
        val weighIn = WeightEntry(calendarDate = "2026-11-25", date = 2L, weight = 79_000.0)
        val before = WeightEntry(calendarDate = "2026-10-02", date = 1L, weight = 80_000.0)
        val current = snapshot(week, weights = listOf(weighIn), before = before)
        val previous = snapshot(prevWeek)
        val summary = summarize(
            TrendsPeriod.Week,
            current,
            previous,
            null,
            afterWeek,
        )
        val w = summary.weight!!
        assertEquals(-1.0, w.change!!.delta, eps)
        assertEquals(d("2026-10-02"), w.referenceDate)
    }

    @Test
    fun emptyPeriodAndFailedParts() {
        val offline = GarminException.Network(java.io.IOException("offline"))
        val failed = snapshot(week).copy(days = Part.Failed(offline))
        val s = summarize(TrendsPeriod.Week, failed, null, null, afterWeek)
        assertTrue(s.isEmpty)
        assertEquals(listOf(TrendsInput.Days), s.failed.inputs)
        assertEquals(offline, s.failed.error)
        assertNotNull(s.steps)
    }

    // ------------------------------------------------------------ month

    @Test
    fun monthIntensityIsMeanPerWeekAndInsightsAtMostTwo() {
        val month = DateRange.month(d("2026-11-01")) // 30 days
        val days = month.days().map { day(it.toString(), steps = 9_000.0, moderate = 30) } // 900 min total
        val s = summarize(
            TrendsPeriod.Month,
            snapshot(month, days = days),
            null,
            null,
            afterWeek,
        )
        assertEquals(900.0, s.intensity.total!!, eps)
        assertEquals(900.0 / (30 / 7.0), s.intensity.perWeekAverage!!, eps)
        assertTrue(s.insights.any { it is TrendInsight.IntensityMonthAverageReached })
        assertTrue(s.insights.size <= 2)
        assertEquals(30, s.steps.validDays)
    }

    @Test
    fun runningMonthUsesElapsedWeeksOnly() {
        val month = DateRange.month(d("2026-12-01"))
        val days = listOf(day("2026-12-01", moderate = 70), day("2026-12-02", moderate = 80))
        val today = d("2026-12-07") // 7 elapsed days = 1 week
        val s = summarize(
            TrendsPeriod.Month,
            snapshot(month, days = days),
            null,
            null,
            today,
        )
        assertEquals(150.0, s.intensity.perWeekAverage!!, eps)
        assertEquals(31, s.days.size)
    }

    @Test
    fun previousPeriodRanges() {
        assertEquals(prevWeek, TrendsPeriod.Week.previous(week))
        val march = DateRange.month(d("2026-03-15"))
        assertEquals(
            DateRange(d("2026-02-01"), d("2026-02-28")),
            TrendsPeriod.Month.previous(march),
        )
    }

    // ------------------------------------------------------------ empty states (ux-empty-states.md 5)

    @Test
    fun aZeroStepDayIsATickNotADataDay() {
        val current = snapshot(
            week,
            days = listOf(
                day("2026-11-23", steps = 0.0),
                day("2026-11-24", steps = 9_000.0),
                day("2026-11-25"),
            ),
        )
        val s = summarize(TrendsPeriod.Week, current, null, null, afterWeek)
        assertEquals(listOf(true, false, false, false, false, false, false), s.steps.zeroDays)
        // Left out of the average and the "days with data".
        assertNull(s.steps.perDay[0])
        assertEquals(1, s.steps.validDays)
        assertEquals(PeriodCoverage(1, 7), s.coverage(s.steps.perDay))
    }

    @Test
    fun futureDaysStartAfterToday() {
        val current = snapshot(week)
        val wednesday = summarize(
            TrendsPeriod.Week,
            current,
            null,
            null,
            d("2026-11-25"),
        )
        assertEquals(3, wednesday.futureFrom)
        val sunday = summarize(
            TrendsPeriod.Week,
            current,
            null,
            null,
            d("2026-11-29"),
        )
        assertNull(sunday.futureFrom)
    }

    @Test
    fun theBaselineTellsWhetherTheWatchSentAnythingBefore() {
        val current = snapshot(week)
        val none = summarize(
            TrendsPeriod.Week,
            current,
            null,
            emptyList(),
            afterWeek,
        )
        assertEquals(false, none.baselineHasData)
        val flagOff = DailySummaryV2(
            calendarDate = "2026-11-20",
            movement = MovementV2(steps = GoalValueV2(value = 0.0)),
            includesWellnessData = false,
        )
        assertEquals(
            false,
            summarize(TrendsPeriod.Week, current, null, listOf(flagOff), afterWeek)
                .baselineHasData,
        )
        val worn = day("2026-11-20", steps = 4_000.0)
        assertEquals(
            true,
            summarize(TrendsPeriod.Week, current, null, listOf(worn), afterWeek)
                .baselineHasData,
        )
        // Not loaded: unknown, never a new user.
        assertNull(
            summarize(
                TrendsPeriod.Week,
                current,
                null,
                null,
                afterWeek,
            ).baselineHasData,
        )
    }
}
