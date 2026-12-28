// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.topic
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.repository.LatestWeighIn
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.feature.me.MeFixtures.day
import io.github.saltboard.feature.me.MeFixtures.hrv
import io.github.saltboard.feature.me.MeFixtures.night
import io.github.saltboard.feature.me.MeFixtures.ride
import io.github.saltboard.feature.me.MeFixtures.run
import io.github.saltboard.feature.me.MeFixtures.weighIn
import io.github.saltboard.feature.today.TodayModelBuilder
import io.github.saltboard.feature.today.TodayParts
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.SyntheticAccount
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The list of all metrics: complete, grouped, and with the latest value of each. */
class AllMetricsTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val today = LocalDate.parse("2026-12-21")

    @Test
    fun everyMetricIsListedOnceUnderItsTopic() {
        val groups = AllMetrics.groups(showWeight = true)
        val listed = groups.flatMap { (_, metrics) -> metrics }
        assertEquals(DetailMetric.entries.toSet(), listed.toSet())
        assertEquals(listed.size, listed.toSet().size)
        groups.forEach { (topic, metrics) -> assertTrue(metrics.all { it.topic == topic }) }
    }

    @Test
    fun showWeightOffLeavesOnlyTheWeightOut() {
        val groups = AllMetrics.groups(showWeight = false)
        val listed = groups.flatMap { (_, metrics) -> metrics }.toSet()
        assertEquals(DetailMetric.entries.toSet() - DetailMetric.Weight, listed)
        assertFalse("an empty topic", groups.any { (topic, _) -> topic == Topic.Body })
    }

    @Test
    fun theLatestValueCarriesItsDay() {
        val yesterday = today.minusDays(1)
        val parts = MeParts(
            today = today,
            // Today has steps and no resting heart rate yet.
            days = Part.Loaded(
                listOf(day(yesterday), day(today, steps = 321).copy(heartRate = null)),
            ),
            nights = Part.Loaded(listOf(night(yesterday, seconds = 27_000))),
            hrv = Part.Loaded(listOf(hrv(yesterday, ms = 44), hrv(today, ms = null))),
            vo2 = Part.Loaded(
                Vo2Read(listOf(run(yesterday, 48.4), ride(today, 55.0)), today.minusDays(200)),
            ),
            fitnessAge = Part.Loaded(DatedAge(MeFixtures.AGE, yesterday)),
            weighIn = Part.Loaded(weighIn(today.minusDays(9), 78.3)),
        )
        val readings = AllMetrics.readings(parts)
        assertEquals(MetricReading(321.0, today), readings[DetailMetric.Steps])
        assertEquals(MetricReading(50.0, yesterday), readings[DetailMetric.HeartRate])
        assertEquals(MetricReading(7.5, yesterday), readings[DetailMetric.Sleep])
        assertEquals(MetricReading(44.0, yesterday), readings[DetailMetric.Hrv])
        // The sport Me shows, whole.
        assertEquals(MetricReading(48.0, yesterday), readings[DetailMetric.Vo2Max])
        assertEquals(MetricReading(35.4, yesterday), readings[DetailMetric.FitnessAge])
        assertEquals(MetricReading(78.3, today.minusDays(9)), readings[DetailMetric.Weight])
        assertNull("not in the data", readings[DetailMetric.Spo2])
    }

    @Test
    fun aDayWithoutWellnessDataHasNoReading() {
        val empty = DailySummaryV2(calendarDate = "$today", includesWellnessData = false)
        val parts = MeParts(today, days = Part.Loaded(listOf(empty)))
        assertEquals(emptyMap<DetailMetric, MetricReading>(), AllMetrics.readings(parts))
    }

    /**
     * Every row says what Today, or where Today has no such number the detail, says about the day.
     * The days behind Me are two hours older here than Today's own numbers.
     */
    @Test
    fun everyRowSaysWhatTodayOrTheDetailSays() {
        val now = LocalDateTime.parse("2026-12-21T18:00:00")
        val account = SyntheticAccount(QaDataSet.TypicalDay, now, zone)
        val earlier = SyntheticAccount(QaDataSet.TypicalDay, now.minusHours(2), zone)
        val days = ScreenRequests.dayContext(today)
        val summary = account.dailySummary(today)!!
        val estimates = account.maxMetrics(days)
        val nights = account.sleepSummaries(days)
        val weighIns = account.weighIns(days)
        val shown = TodayModelBuilder.build(
            TodayParts(
                date = today,
                summary = Part.Loaded(summary),
                sleep = Part.Loaded(account.sleep(today)),
                hrv = Part.Loaded(account.hrv(today)),
                heartRate = Part.Loaded(account.heartRate(today)),
                bodyBattery = Part.Loaded(account.bodyBattery(DateRange.day(today)).single()),
                activities = Part.Loaded(emptyList()),
                vo2Max = Part.Loaded(estimates),
                context = Part.Loaded(account.dailySummaries(days)),
                nights = Part.Loaded(nights),
            ),
            zone,
            nowMillis = account.nowMillis,
        )
        val readings = AllMetrics.readings(
            MeParts(
                today = today,
                days = Part.Loaded(earlier.dailySummaries(days)),
                nights = Part.Loaded(nights),
                hrv = Part.Loaded(account.hrvSummaries(days)),
                vo2 = Part.Loaded(Vo2Read(estimates, days.start)),
                fitnessAge = Part.Loaded(DatedAge(account.fitnessAge(today), today)),
                weighIn = Part.Loaded(LatestWeighIn.of(weighIns, today)),
            ),
            DatedSummary(summary, today),
        )
        val expected = mapOf(
            DetailMetric.HeartRate to shown.vitals.restingHr,
            DetailMetric.Hrv to shown.vitals.hrv?.lastNight,
            DetailMetric.BodyBattery to shown.bodyBattery.level,
            DetailMetric.Stress to shown.vitals.stress?.average,
            DetailMetric.Spo2 to shown.spo2.valueOrNull?.average,
            DetailMetric.Sleep to shown.sleep.valueOrNull?.sleepSeconds?.div(3_600.0),
            DetailMetric.Steps to shown.steps.count,
            // Today adds up the week; the row and the headline of the detail are the day's.
            DetailMetric.Intensity to summary.intensityMinutes,
            DetailMetric.ActiveKcal to shown.calories?.active,
            DetailMetric.Distance to shown.steps.distanceMeters,
            DetailMetric.Weight to weighIns.last().weightKg,
            DetailMetric.Vo2Max to FitnessMath.vo2Estimates(estimates).last().rounded,
            DetailMetric.FitnessAge to account.fitnessAge(today)?.fitnessAge,
        )
        assertEquals("a new metric", DetailMetric.entries.toSet(), expected.keys)
        expected.forEach { (metric, value) ->
            val number = checkNotNull(value) { "$metric" }.toDouble()
            assertEquals("$metric", number, readings[metric]!!.value, tolerance(metric))
        }
        assertEquals(55.0, readings[DetailMetric.BodyBattery]!!.value, 0.0)
    }

    /** After midnight the last day's own summary stands in, with its day; a newer value wins. */
    @Test
    fun theSummaryOfTheLastDayKeepsItsDay() {
        val yesterday = today.minusDays(1)
        val account = SyntheticAccount(
            QaDataSet.TypicalDay,
            LocalDateTime.of(yesterday, LocalTime.of(22, 40)),
            zone,
        )
        val summary = DatedSummary(account.dailySummary(yesterday)!!, yesterday)
        val readings = AllMetrics.readings(MeParts(today), summary)
        assertEquals(MetricReading(55.0, yesterday), readings[DetailMetric.BodyBattery])

        val days = Part.Loaded(listOf(day(today, steps = 321)))
        val newer = AllMetrics.readings(MeParts(today, days = days), summary)
        assertEquals(MetricReading(321.0, today), newer[DetailMetric.Steps])
        assertEquals(MetricReading(55.0, yesterday), newer[DetailMetric.BodyBattery])
    }

    /** Today rounds two values before it keeps them; the list when it draws them. */
    private fun tolerance(metric: DetailMetric): Double =
        if (metric == DetailMetric.ActiveKcal || metric == DetailMetric.Spo2) 0.5 else 1e-6
}
