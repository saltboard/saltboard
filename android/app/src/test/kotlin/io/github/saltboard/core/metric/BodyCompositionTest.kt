// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.WeightEntry
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Body composition rules (docs/ux-metric-detail.md "Weight") on synthetic weigh-ins. */
class BodyCompositionTest {
    private val eps = 1e-9
    private val start = LocalDate.parse("2026-09-01")

    private fun entry(
        day: LocalDate,
        hour: Int,
        kg: Double,
        fat: Double? = null,
        muscleKg: Double? = null,
    ) = WeightEntry(
        calendarDate = day.toString(),
        date = day.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg * 1000,
        bodyFat = fat,
        muscleMass = muscleKg?.times(1000),
    )

    private fun reading(offset: Long, kg: Double, fat: Double? = null, muscle: Double? = null) =
        CompositionReading(start.plusDays(offset), kg, fat, muscle)

    /** Body water (#136): kept within 20–85 %, 0 (no measurement) and scale errors dropped. */
    @Test
    fun readingsKeepPlausibleBodyWater() {
        fun water(day: Long, percent: Double?) = WeightEntry(
            calendarDate = start.plusDays(day).toString(),
            date = 1L,
            weight = 80_000.0,
            bodyWater = percent,
        )
        val readings = BodyCompositionMath.readings(
            listOf(water(0, 55.4), water(1, 0.0), water(2, 97.0), water(3, null), water(4, 20.0)),
        )
        assertEquals(listOf(55.4, null, null, null, 20.0), readings.map { it.waterPercent })
        val water = BodyCompositionMath.value(readings[0], CompositionMetric.BodyWater)
        assertEquals(55.4, water!!, eps)
    }

    @Test
    fun readingsKeepTheLastWeighInOfTheDayAndDropImplausibleValues() {
        val day = start
        val readings = BodyCompositionMath.readings(
            listOf(
                entry(day, 21, 80.4, fat = 25.0, muscleKg = 35.0),
                entry(day, 7, 80.0, fat = 24.0, muscleKg = 34.0),
                // Manual entry: 0 body fat, no muscle.
                entry(day.plusDays(1), 7, 79.9, fat = 0.0),
                // Scale errors: 90 % body fat, muscle heavier than the body.
                entry(day.plusDays(2), 7, 79.8, fat = 90.0, muscleKg = 85.0),
                WeightEntry(calendarDate = day.plusDays(3).toString(), weight = 0.0),
            ),
        )
        assertEquals(3, readings.size)
        assertEquals(CompositionReading(day, 80.4, 25.0, 35.0), readings[0])
        assertEquals(CompositionReading(day.plusDays(1), 79.9, null, null), readings[1])
        assertEquals(CompositionReading(day.plusDays(2), 79.8, null, null), readings[2])
        assertEquals(20.1, readings[0].fatMassKg!!, eps)
        assertNull(readings[1].fatMassKg)
    }

    @Test
    fun trendNeedsThreeWeighInsInFourteenDays() {
        val values = mapOf(
            start to 80.0,
            start.plusDays(5) to 81.0,
            start.plusDays(13) to 82.0,
            // 14 days after the previous one: alone in its window.
            start.plusDays(27) to 90.0,
        )
        val trend = BodyCompositionMath.trend(values)
        assertEquals(setOf(start.plusDays(13)), trend.keys)
        assertEquals(81.0, trend.getValue(start.plusDays(13)), eps)
        // Sparse weigher: no line at all.
        assertTrue(
            BodyCompositionMath.trend(mapOf(start to 80.0, start.plusDays(20) to 79.0)).isEmpty(),
        )
    }

    /** The days (from [start]) of each stretch of the line that a window of [days] shows. */
    private fun line(vararg readings: Long, days: LongRange = 0L..60L): List<List<Long>> {
        val values = readings.associate { start.plusDays(it) to 80.0 }
        val window = DateRange(start.plusDays(days.first), start.plusDays(days.last))
        return BodyCompositionMath.trendLine(values, window)
            .map { stretch -> stretch.map { ChronoUnit.DAYS.between(start, it.date) } }
    }

    @Test
    fun aLineNeedsTwoNeighbouringAveragesInTheWindow() {
        assertEquals(emptyList<List<Long>>(), line())
        // Exactly three readings are one average.
        assertEquals(emptyList<List<Long>>(), line(0, 5, 10))
        assertEquals(listOf(listOf(10L, 12L)), line(0, 5, 10, 12))
        // The average of day 10 is before the window; the readings there count in that of day 12.
        assertEquals(emptyList<List<Long>>(), line(0, 5, 10, 12, days = 11L..17L))
        assertEquals(listOf(listOf(12L, 14L)), line(0, 5, 10, 12, 14, days = 11L..17L))
    }

    @Test
    fun aLineBreaksWhereAveragesAreMoreThanFourteenDaysApart() {
        // Averages on day 13 and 26, then on day 13 and 28.
        assertEquals(listOf(listOf(13L, 26L)), line(0, 1, 13, 15, 26))
        assertEquals(emptyList<List<Long>>(), line(0, 1, 13, 15, 27, 28))
        // Two stretches, and an average alone after them.
        assertEquals(
            listOf(listOf(2L, 3L), listOf(22L, 23L)),
            line(0, 1, 2, 3, 20, 21, 22, 23, 50, 51, 52),
        )
    }

    @Test
    fun changeNeedsSixWeighInsWithBodyFatFourWeeksApart() {
        val five = (0L..4L).map { reading(it * 10, 80.0, 25.0) }
        assertNull(BodyCompositionMath.change(five))
        // Six, but the groups' mean dates are 21 days apart.
        val close = listOf(0L, 1L, 2L, 21L, 22L, 23L).map { reading(it, 80.0, 25.0) }
        assertNull(BodyCompositionMath.change(close))
        // Weigh-ins without body fat do not count.
        val noFat = (0L..5L).map { reading(it * 10, 80.0) }
        assertNull(BodyCompositionMath.change(noFat))
    }

    @Test
    fun recompositionWeightFlatFatDownMuscleUp() {
        // First 3: 80 kg at 25 % (20 kg fat), 35 kg muscle;
        // last 3: 80.2 kg at 23 % (18.446 kg fat), 36 kg muscle.
        val early = listOf(0L, 2L, 4L).map { reading(it, 80.0, 25.0, 35.0) }
        val middle = listOf(reading(30, 81.0, 26.0, 35.5))
        val late = listOf(56L, 58L, 60L).map { reading(it, 80.2, 23.0, 36.0) }
        val change = BodyCompositionMath.change(early + middle + late)
        assertNotNull(change)
        change!!
        assertEquals(start, change.from)
        assertEquals(start.plusDays(60), change.to)
        assertEquals(MassDirection.DOWN, change.fatMass.direction)
        assertEquals(80.2 * 0.23 - 20.0, change.fatMass.deltaKg, eps)
        assertEquals(MassDirection.UP, change.muscle!!.direction)
        assertEquals(1.0, change.muscle!!.deltaKg, eps)
        assertEquals(MassDirection.SAME, change.weight.direction)
        assertTrue(change.isRecomposition)
    }

    @Test
    fun muscleOnlyWhenEveryComparedWeighInHasIt() {
        val readings = listOf(0L, 2L, 4L).map { reading(it, 80.0, 25.0, 35.0) } +
            listOf(reading(56, 79.0, 24.0, null)) +
            listOf(58L, 60L).map { reading(it, 79.0, 24.0, 35.0) }
        val change = BodyCompositionMath.change(readings)!!
        assertNull(change.muscle)
        assertFalse(change.isRecomposition)
    }

    @Test
    fun exactlyTheThresholdCountsAsAChange() {
        assertEquals(MassDirection.DOWN, BodyCompositionMath.massChange(-0.5).direction)
        assertEquals(MassDirection.UP, BodyCompositionMath.massChange(0.5).direction)
        assertEquals(MassDirection.SAME, BodyCompositionMath.massChange(0.49).direction)
        // In pounds the band is 0.5 kg in pounds.
        assertEquals(
            MassDirection.SAME,
            BodyCompositionMath.massChange(1.0, threshold = 1.1).direction,
        )
    }
}
