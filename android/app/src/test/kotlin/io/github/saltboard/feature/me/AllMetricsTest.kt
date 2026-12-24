// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.topic
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.repository.Part
import io.github.saltboard.feature.me.MeFixtures.day
import io.github.saltboard.feature.me.MeFixtures.hrv
import io.github.saltboard.feature.me.MeFixtures.night
import io.github.saltboard.feature.me.MeFixtures.ride
import io.github.saltboard.feature.me.MeFixtures.run
import io.github.saltboard.feature.me.MeFixtures.weighIn
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The list of all metrics: complete, grouped, and with the latest value of each. */
class AllMetricsTest {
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
        // The sport Me shows, whole as on the watch.
        assertEquals(MetricReading(48.0, yesterday), readings[DetailMetric.Vo2Max])
        assertEquals(MetricReading(35.0, yesterday), readings[DetailMetric.FitnessAge])
        assertEquals(MetricReading(78.3, today.minusDays(9)), readings[DetailMetric.Weight])
        assertNull("not in the data", readings[DetailMetric.Spo2])
    }

    @Test
    fun aDayWithoutWellnessDataHasNoReading() {
        val empty = DailySummaryV2(calendarDate = "$today", includesWellnessData = false)
        val parts = MeParts(today, days = Part.Loaded(listOf(empty)))
        assertEquals(emptyMap<DetailMetric, MetricReading>(), AllMetrics.readings(parts))
    }
}
