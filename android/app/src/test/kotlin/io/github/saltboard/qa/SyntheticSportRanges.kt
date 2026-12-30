// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import java.time.LocalTime

/** The part of a day an activity starts in. */
internal enum class DayPart { Morning, Afternoon, Evening }

/**
 * What an ordinary active amateur does in one sport. One number from 0 to 1, how hard the session
 * is, picks the value inside [speed], [heartRate], [kcalPerHour] and [climbPerKm] alike, so a fast
 * run is also the one with the high heart rate. Times count the time in motion.
 */
internal data class SportRanges(
    val minutes: ClosedFloatingPointRange<Double>,
    /** m/s, slow to fast; null for a sport without a distance. */
    val speed: ClosedFloatingPointRange<Double>?,
    /** The average heart rate in bpm. */
    val heartRate: ClosedFloatingPointRange<Double>,
    val kcalPerHour: ClosedFloatingPointRange<Double>,
    /** Intensity minutes in a minute of the sport. */
    val moderate: Double,
    val vigorous: Double,
    /** When it starts on a weekday; at a weekend it is the morning or the afternoon. */
    val weekday: List<DayPart>,
    /** Meters up in a kilometer; null for a sport without a climb. */
    val climbPerKm: ClosedFloatingPointRange<Double>? = null,
    /** Meters in a step; null for a sport that is not on foot. */
    val stepMeters: Double? = null,
    /** No morning starts before: the watch's wearer is up, or the lifts run. */
    val earliest: LocalTime = SyntheticTraining.EARLIEST,
    /** The distance is a multiple of this many meters: a swimmer counts lengths. */
    val roundTo: Double? = null,
)

/** The values between the two ends at [share], 0 to 1. */
internal fun ClosedFloatingPointRange<Double>.at(share: Double): Double =
    start + (endInclusive - start) * share

/** m/s of a slow and a fast pace, each in seconds for [meters]. */
private fun pace(slow: Int, fast: Int, meters: Double = 1_000.0) = meters / slow..meters / fast

private fun kmh(slow: Double, fast: Double) = slow / 3.6..fast / 3.6

private val MORNING_OR_EVENING = listOf(DayPart.Morning, DayPart.Evening)

private val RANGES = mapOf(
    // 5:20 to 6:20 /km.
    SyntheticActivityKind.Running to SportRanges(
        minutes = 28.0..60.0,
        speed = pace(380, 320),
        heartRate = 142.0..160.0,
        kcalPerHour = 600.0..750.0,
        moderate = 0.3,
        vigorous = 0.6,
        weekday = MORNING_OR_EVENING,
        climbPerKm = 3.0..10.0,
        stepMeters = 1.0,
    ),
    // 10:30 to 13:20 /km.
    SyntheticActivityKind.Walking to SportRanges(
        minutes = 30.0..70.0,
        speed = pace(800, 630),
        heartRate = 92.0..110.0,
        kcalPerHour = 220.0..320.0,
        moderate = 0.4,
        vigorous = 0.0,
        weekday = MORNING_OR_EVENING,
        climbPerKm = 2.0..8.0,
        stepMeters = 0.75,
    ),
    // The waves and the way between them.
    SyntheticActivityKind.Wakesurfing to SportRanges(
        minutes = 35.0..65.0,
        speed = kmh(9.0, 10.5),
        heartRate = 100.0..115.0,
        kcalPerHour = 300.0..420.0,
        moderate = 0.4,
        vigorous = 0.1,
        weekday = listOf(DayPart.Afternoon),
    ),
    // 1:50 to 2:20 /100 m.
    SyntheticActivityKind.LapSwimming to SportRanges(
        minutes = 25.0..45.0,
        speed = pace(140, 110, 100.0),
        heartRate = 122.0..142.0,
        kcalPerHour = 450.0..600.0,
        moderate = 0.5,
        vigorous = 0.3,
        weekday = MORNING_OR_EVENING,
        roundTo = 100.0,
    ),
    SyntheticActivityKind.Strength to SportRanges(
        minutes = 35.0..60.0,
        speed = null,
        heartRate = 102.0..122.0,
        kcalPerHour = 280.0..400.0,
        moderate = 0.4,
        vigorous = 0.1,
        weekday = MORNING_OR_EVENING,
    ),
    // 13:00 to 18:00 /km.
    SyntheticActivityKind.Hiking to SportRanges(
        minutes = 75.0..150.0,
        speed = pace(1_080, 780),
        heartRate = 110.0..130.0,
        kcalPerHour = 350.0..480.0,
        moderate = 0.5,
        vigorous = 0.1,
        weekday = listOf(DayPart.Afternoon),
        climbPerKm = 15.0..35.0,
        stepMeters = 0.7,
    ),
    // 2:00 to 2:20 /500 m.
    SyntheticActivityKind.IndoorRowing to SportRanges(
        minutes = 20.0..40.0,
        speed = pace(140, 120, 500.0),
        heartRate = 138.0..156.0,
        kcalPerHour = 550.0..700.0,
        moderate = 0.4,
        vigorous = 0.5,
        weekday = MORNING_OR_EVENING,
    ),
    SyntheticActivityKind.OpenWater to SportRanges(
        minutes = 25.0..45.0,
        speed = pace(140, 110, 100.0),
        heartRate = 122.0..142.0,
        kcalPerHour = 450.0..600.0,
        moderate = 0.5,
        vigorous = 0.3,
        weekday = listOf(DayPart.Afternoon),
    ),
    // 25 to 60 km.
    SyntheticActivityKind.Cycling to SportRanges(
        minutes = 63.0..124.0,
        speed = kmh(24.0, 29.0),
        heartRate = 126.0..145.0,
        kcalPerHour = 480.0..650.0,
        moderate = 0.5,
        vigorous = 0.3,
        weekday = MORNING_OR_EVENING,
        climbPerKm = 4.0..11.0,
    ),
    // A day on the pistes without the lifts.
    SyntheticActivityKind.Skiing to SportRanges(
        minutes = 100.0..180.0,
        speed = kmh(9.5, 12.0),
        heartRate = 105.0..125.0,
        kcalPerHour = 300.0..420.0,
        moderate = 0.4,
        vigorous = 0.1,
        weekday = listOf(DayPart.Morning),
        earliest = LocalTime.of(9, 0),
    ),
)

/** The table's row of a sport. */
internal val SyntheticActivityKind.ranges: SportRanges get() = RANGES.getValue(this)
