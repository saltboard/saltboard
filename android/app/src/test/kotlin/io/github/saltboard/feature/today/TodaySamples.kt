// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ClockWindow
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.Vo2Estimate
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Tile
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.chart.DayPoint
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Synthetic values with the longest words and numbers the cards of Today have to hold. */
internal object TodaySamples {
    val steps = StepsModel(count = 23_456, goal = 10_000, distanceMeters = 23_400.0)
    val bodyBattery = BodyBatteryModel(
        level = 100,
        levelAt = 12.5,
        high = 100,
        highAt = 10.2,
        low = 20,
        lowAt = 11.6,
        charged = 100,
        drained = 100,
        curve = listOf(
            DayPoint(0.0, 60.0),
            DayPoint(10.2, 100.0),
            DayPoint(11.6, 20.0),
            DayPoint(12.5, 100.0),
        ),
    )
    val intensity = IntensityModel(minutes = 1_234, goal = 150, isWeekly = true)
    val stress = StressTile(23, StressBand.Rest, 44.6, 30.2, 15.2, 5.0)
    val night = SleepModel(
        score = 100,
        qualifier = "FAIR",
        sleepSeconds = 42_180,
        deepSeconds = 13_980,
        lightSeconds = 13_800,
        remSeconds = 14_400,
        awakeSeconds = 3_540,
        bedtime = LocalTime.of(22, 57),
        wake = LocalTime.of(10, 44),
        tonightNeedMinutes = 445,
        tonightBedtime = ClockWindow(LocalTime.of(22, 35), LocalTime.of(22, 55)),
    )
    val heartRate = HeartRateModel(
        hours = List(50) { it / 4.0 },
        bpm = List(50) { 60.0 + it },
        min = 50,
        max = 150,
        resting = 52,
    )

    fun activity(type: String, group: ActivityGroup, id: Long = 1) = ActivityRowModel(
        id = id,
        name = null,
        typeKey = type,
        group = group,
        start = LocalDateTime.of(2026, 11, 29, 12, 41),
        durationSeconds = 16_749.0,
        distanceMeters = 113_700.0,
        averageHr = 138,
        averageSpeedMps = 1.05,
        maxSpeedMps = 26.2,
    )

    val fitness = FitnessCardModel(
        Vo2Tile(
            estimate = Vo2Estimate(LocalDate.of(2026, 11, 26), 48.3, 48, Vo2Sport.Cycling),
            change = Change(1.7, Direction.Up, Tone.Good),
            changeDays = 90,
            stale = false,
        ),
        FitnessAgeTile(35, actualAge = 41, achievable = 32, from = LocalDate.of(2026, 11, 28)),
    )
}
