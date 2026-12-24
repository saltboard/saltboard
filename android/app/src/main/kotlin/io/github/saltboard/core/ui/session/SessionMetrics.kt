// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import io.github.saltboard.core.metric.LengthPace
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.metric.SessionNumbers
import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.core.metric.isRowing
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityRuns
import kotlin.math.abs
import kotlin.math.roundToLong

/*
 * Which numbers the share image and the joined view show, and how they are written
 * (docs/ux-activity-extras.md 3.2): the same for one activity and for the totals of joined
 * sessions.
 */

/** A metric of a session; the label comes from string resources by kind ([metricLabel]). */
enum class SessionMetricKind {
    Distance,
    Duration,
    AvgPace,
    AvgSpeed,
    AvgHr,
    MaxHr,
    ElevGain,
    Calories,
    Pace100,

    /** The rowing split, time per 500 m (#260). */
    Pace500,
    Intervals,
    Waves,
    LongestWave,
    MaxSpeed,
    OnTheWater,
}

/**
 * A formatted metric: [number] and its unit symbol ("km", "/km", "bpm"). Words (e.g. "waves") are chosen by the
 * screen from the kind, so [unit] is empty for them. [count] carries the plural quantity for those.
 */
data class SessionMetric(
    val kind: SessionMetricKind,
    val number: String,
    val unit: String = "",
    val count: Int = 0,
)

/** The large metric and the others in default order (the share image shows the first three). */
data class SessionMetrics(val hero: SessionMetric?, val others: List<SessionMetric>) {
    /** The metric of [kind], wherever it stands; null when there is none. */
    operator fun get(kind: SessionMetricKind): SessionMetric? =
        hero?.takeIf { it.kind == kind } ?: others.firstOrNull { it.kind == kind }
}

/**
 * [numbers] as the metrics of a session of [typeKey]: distances in [swimUnit] for a swim, else in
 * [units]. [intervals] are a pool swim's, which have no total over several sessions.
 */
internal fun sessionMetrics(
    typeKey: String,
    numbers: SessionNumbers,
    swimUnit: LengthUnit,
    units: UnitSystem,
    intervals: SessionMetric? = null,
): SessionMetrics {
    val sport = SessionSport.of(typeKey)
    val rowing = isRowing(typeKey)
    val waves = (numbers.waves ?: 0) > 0
    val all = (
        basicMetrics(sport, numbers, swimUnit, units) +
            speedMetrics(numbers, swimUnit, units, rowing) +
            (if (waves) waveMetrics(numbers, units) else emptyList()) +
            intervals
        )
        .filterNotNull().associateBy { it.kind }
    val (heroKind, defaults) = defaultKinds(sport, waves, rowing)
    val hero = all[heroKind] ?: all[SessionMetricKind.Duration]
    val order = defaults + SessionMetricKind.entries.filter { it !in defaults }
    val unsuitable = unsuitableKinds(sport, rowing)
    return SessionMetrics(
        hero,
        order.filter { it != hero?.kind && it !in unsuitable }.mapNotNull { all[it] },
    )
}

/** Distance, time, heart rate, climb and calories; each null when there is nothing to show. */
private fun basicMetrics(
    sport: SessionSport,
    numbers: SessionNumbers,
    swimUnit: LengthUnit,
    units: UnitSystem,
): List<SessionMetric?> {
    val swim = sport == SessionSport.PoolSwim || sport == SessionSport.OpenWater
    val climbs = !swim && sport != SessionSport.WaterSport
    return listOf(
        distanceMetric(numbers.distanceMeters, swimUnit.takeIf { swim }, units),
        numbers.durationSeconds.positive()
            ?.let { SessionMetric(SessionMetricKind.Duration, clock(it)) },
        numbers.averageHr.positive()
            ?.let {
                SessionMetric(SessionMetricKind.AvgHr, Format.integer(it), Format.bpmSymbol())
            },
        numbers.maxHr.positive()
            ?.let {
                SessionMetric(SessionMetricKind.MaxHr, Format.integer(it), Format.bpmSymbol())
            },
        numbers.elevationGainMeters.positive()?.takeIf { climbs }?.let {
            val gain = Format.elevationMeasure(it, units)
            SessionMetric(SessionMetricKind.ElevGain, gain.number, gain.unit.symbol)
        },
        numbers.calories.positive()?.let {
            SessionMetric(SessionMetricKind.Calories, Format.integer(it), Format.kcalSymbol())
        },
    )
}

private fun speedMetrics(
    numbers: SessionNumbers,
    swimUnit: LengthUnit,
    units: UnitSystem,
    rowing: Boolean,
): List<SessionMetric?> {
    val average = numbers.averageSpeedMps.positive()
    return listOf(
        average?.let {
            val pace = clock(units.paceSeconds(it))
            SessionMetric(SessionMetricKind.AvgPace, pace, units.paceUnit.symbol)
        },
        average?.let { speedMetric(SessionMetricKind.AvgSpeed, it, units) },
        pacePerLength(SessionMetricKind.Pace100, average, PaceLength.swim(swimUnit)),
        average.takeIf { rowing }
            ?.let { pacePerLength(SessionMetricKind.Pace500, it, PaceLength.Rowing500m) },
        numbers.maxSpeedMps.positive()?.let { speedMetric(SessionMetricKind.MaxSpeed, it, units) },
    )
}

private fun waveMetrics(numbers: SessionNumbers, units: UnitSystem): List<SessionMetric?> = listOf(
    waveCount(numbers.waves ?: 0),
    numbers.longestWaveMeters?.let {
        val longest = Format.elevationMeasure(it, units)
        SessionMetric(SessionMetricKind.LongestWave, longest.number, longest.unit.symbol)
    },
    numbers.activeSeconds.positive()
        ?.let { SessionMetric(SessionMetricKind.OnTheWater, clock(it)) },
)

internal fun waveCount(waves: Int): SessionMetric =
    SessionMetric(SessionMetricKind.Waves, Format.integer(waves), count = waves)

private fun Double?.positive(): Double? = this?.takeIf { it > 0.0 }

/** The large metric of a sport and the three beside it (the table in 3.2). */
private fun defaultKinds(
    sport: SessionSport,
    waves: Boolean,
    rowing: Boolean,
): Pair<SessionMetricKind, List<SessionMetricKind>> = when (sport) {
    SessionSport.WaterSport -> if (waves) {
        SessionMetricKind.Waves to
            listOf(
                SessionMetricKind.LongestWave,
                SessionMetricKind.MaxSpeed,
                SessionMetricKind.OnTheWater,
            )
    } else {
        SessionMetricKind.Duration to
            listOf(SessionMetricKind.MaxSpeed, SessionMetricKind.Distance, SessionMetricKind.AvgHr)
    }

    SessionSport.Run, SessionSport.Walk ->
        SessionMetricKind.Distance to
            listOf(SessionMetricKind.Duration, SessionMetricKind.AvgPace, SessionMetricKind.AvgHr)

    SessionSport.Hike ->
        SessionMetricKind.Distance to
            listOf(
                SessionMetricKind.Duration,
                SessionMetricKind.AvgPace,
                SessionMetricKind.ElevGain,
            )

    SessionSport.Ride ->
        SessionMetricKind.Distance to
            listOf(
                SessionMetricKind.Duration,
                SessionMetricKind.AvgSpeed,
                SessionMetricKind.ElevGain,
            )

    SessionSport.PoolSwim ->
        SessionMetricKind.Distance to
            listOf(
                SessionMetricKind.Duration,
                SessionMetricKind.Pace100,
                SessionMetricKind.Intervals,
            )

    SessionSport.OpenWater ->
        SessionMetricKind.Distance to
            listOf(SessionMetricKind.Duration, SessionMetricKind.Pace100, SessionMetricKind.AvgHr)

    // Rowing (on the water or the machine): distance, time and the split, as the monitor.
    SessionSport.Other -> if (rowing) {
        SessionMetricKind.Distance to
            listOf(SessionMetricKind.Duration, SessionMetricKind.Pace500, SessionMetricKind.AvgHr)
    } else {
        SessionMetricKind.Duration to
            listOf(SessionMetricKind.Calories, SessionMetricKind.AvgHr, SessionMetricKind.MaxHr)
    }
}

/** Speed-type metrics that do not fit the sport are not offered for swapping. */
private fun unsuitableKinds(sport: SessionSport, rowing: Boolean): Set<SessionMetricKind> =
    when (sport) {
        SessionSport.Run, SessionSport.Walk, SessionSport.Hike -> setOf(
            SessionMetricKind.AvgSpeed,
            SessionMetricKind.Pace100,
        )

        SessionSport.PoolSwim, SessionSport.OpenWater -> setOf(
            SessionMetricKind.AvgPace,
            SessionMetricKind.AvgSpeed,
            SessionMetricKind.MaxSpeed,
        )

        SessionSport.Ride, SessionSport.WaterSport -> setOf(
            SessionMetricKind.AvgPace,
            SessionMetricKind.Pace100,
        )

        // Rowing reads its pace as the split, never per km or mile.
        SessionSport.Other -> if (rowing) {
            setOf(SessionMetricKind.Pace100, SessionMetricKind.AvgPace)
        } else {
            setOf(SessionMetricKind.Pace100)
        }
    }

/** Seconds -> `m:ss` or `h:mm:ss`. */
private fun clock(seconds: Double): String = Format.clock(seconds.roundToLong())

/**
 * Distance hero: swims in whole [swimUnit] (null for other sports), short distances in m or ft,
 * otherwise km or mi with two decimals (none from 100 up).
 */
private fun distanceMetric(
    meters: Double?,
    swimUnit: LengthUnit?,
    units: UnitSystem,
): SessionMetric? {
    val m = meters?.takeIf { it > 0.0 } ?: return null
    if (swimUnit != null) {
        val length = Format.lengthMeasure(m, swimUnit)
        return SessionMetric(SessionMetricKind.Distance, length.number, length.unit.symbol)
    }
    if (m < units.shortDistanceBelowMeters) {
        val short = Format.elevationMeasure(m, units)
        return SessionMetric(SessionMetricKind.Distance, short.number, short.unit.symbol)
    }
    val value = units.distance(m)
    val digits = if (value >= 100) 0 else 2
    return SessionMetric(
        SessionMetricKind.Distance,
        Format.decimal(value, digits),
        units.distanceUnit.symbol,
    )
}

/** A pace of [mps] per [length] ([LengthPace]): `3:31 /100 m`, the split `2:05 /500 m`. */
private fun pacePerLength(
    kind: SessionMetricKind,
    mps: Double?,
    length: PaceLength,
): SessionMetric? = LengthPace.of(mps, length)?.let {
    SessionMetric(kind, clock(it.seconds), Format.paceLengthSymbol(length))
}

/** A speed (m/s) as km/h or mph. */
private fun speedMetric(kind: SessionMetricKind, mps: Double, units: UnitSystem): SessionMetric {
    val speed = Format.speedMeasure(mps, units)
    return SessionMetric(kind, speed.number, speed.unit.symbol)
}

/** "6 × 100" m or yd when every pool interval has the same distance, else the interval count. */
internal fun intervals(fit: ActivityRuns?, unit: LengthUnit): SessionMetric? {
    val work = fit?.laps.orEmpty().filter {
        it.activeLengths.isNotEmpty() &&
            (it.distanceMeters ?: 0.0) > 0.0
    }
    if (work.size < 2) return null
    val first = work.first().distanceMeters!!
    return if (work.all { abs(it.distanceMeters!! - first) < 0.5 }) {
        val length = Format.lengthMeasure(first, unit)
        SessionMetric(
            SessionMetricKind.Intervals,
            "${Format.integer(work.size)} × ${length.number}",
            length.unit.symbol,
            work.size,
        )
    } else {
        SessionMetric(SessionMetricKind.Intervals, Format.integer(work.size), count = work.size)
    }
}
