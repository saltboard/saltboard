// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.metric.LengthPace
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.metric.SessionNumbers
import io.github.saltboard.core.metric.isRowing
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import kotlin.math.abs
import kotlin.math.roundToLong

/*
 * Which numbers the share image shows, and how they are written (docs/ux-activity-extras.md 3.2):
 * the same for one activity and for the totals of joined sessions.
 */

/** A metric the share image can show; the label comes from string resources by kind. */
enum class ShareMetricKind {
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
data class ShareMetric(
    val kind: ShareMetricKind,
    val number: String,
    val unit: String = "",
    val count: Int = 0,
)

/** The large metric of the image and the others in default order (the first three are shown). */
data class ShareMetrics(val hero: ShareMetric?, val others: List<ShareMetric>)

/**
 * The numbers of [activity]; [fit] adds the waves. Never an elevation the watch recorded wrongly
 * ([ActivitySummary.elevationUnreliable]).
 */
internal fun sessionNumbers(activity: Activity, fit: ActivityRuns?): SessionNumbers {
    val s = activity.summaryDTO ?: ActivitySummary()
    val waves = fit?.runs?.size
    // With waves the speed is the best one on a wave, not of the boat ride between them.
    val waveSpeed = fit?.maxSpeed?.takeIf { it > 0.0 && (waves ?: 0) > 0 }
    return SessionNumbers(
        durationSeconds = s.duration,
        distanceMeters = s.distance,
        averageSpeedMps = s.averageMovingSpeed?.takeIf { it > 0.0 }
            ?: s.averageSpeed?.takeIf { it > 0.0 },
        maxSpeedMps = waveSpeed ?: s.maxSpeed,
        averageHr = s.averageHR,
        maxHr = s.maxHR,
        elevationGainMeters = s.elevationGain?.takeIf { !s.elevationUnreliable },
        calories = s.calories,
        waves = waves,
        longestWaveMeters = fit?.longest?.distanceMeters,
        activeSeconds = fit?.activeSeconds,
    )
}

/**
 * [numbers] as the metrics of an image of [typeKey]: distances in [swimUnit] for a swim, else in
 * [units]. [intervals] are a pool swim's, which have no total over several sessions.
 */
internal fun shareMetrics(
    typeKey: String,
    numbers: SessionNumbers,
    swimUnit: LengthUnit,
    units: UnitSystem,
    intervals: ShareMetric? = null,
): ShareMetrics {
    val sport = ShareSport.of(typeKey)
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
    val hero = all[heroKind] ?: all[ShareMetricKind.Duration]
    val order = defaults + ShareMetricKind.entries.filter { it !in defaults }
    val unsuitable = unsuitableKinds(sport, rowing)
    return ShareMetrics(
        hero,
        order.filter { it != hero?.kind && it !in unsuitable }.mapNotNull { all[it] },
    )
}

/** Distance, time, heart rate, climb and calories; each null when there is nothing to show. */
private fun basicMetrics(
    sport: ShareSport,
    numbers: SessionNumbers,
    swimUnit: LengthUnit,
    units: UnitSystem,
): List<ShareMetric?> {
    val swim = sport == ShareSport.PoolSwim || sport == ShareSport.OpenWater
    val climbs = !swim && sport != ShareSport.WaterSport
    return listOf(
        distanceMetric(numbers.distanceMeters, swimUnit.takeIf { swim }, units),
        numbers.durationSeconds.positive()
            ?.let { ShareMetric(ShareMetricKind.Duration, clock(it)) },
        numbers.averageHr.positive()
            ?.let { ShareMetric(ShareMetricKind.AvgHr, Format.integer(it), Format.bpmSymbol()) },
        numbers.maxHr.positive()
            ?.let { ShareMetric(ShareMetricKind.MaxHr, Format.integer(it), Format.bpmSymbol()) },
        numbers.elevationGainMeters.positive()?.takeIf { climbs }?.let {
            val gain = Format.elevationMeasure(it, units)
            ShareMetric(ShareMetricKind.ElevGain, gain.number, gain.unit.symbol)
        },
        numbers.calories.positive()?.let {
            ShareMetric(ShareMetricKind.Calories, Format.integer(it), Format.kcalSymbol())
        },
    )
}

private fun speedMetrics(
    numbers: SessionNumbers,
    swimUnit: LengthUnit,
    units: UnitSystem,
    rowing: Boolean,
): List<ShareMetric?> {
    val average = numbers.averageSpeedMps.positive()
    return listOf(
        average?.let {
            val pace = clock(units.paceSeconds(it))
            ShareMetric(ShareMetricKind.AvgPace, pace, units.paceUnit.symbol)
        },
        average?.let { speedMetric(ShareMetricKind.AvgSpeed, it, units) },
        pacePerLength(ShareMetricKind.Pace100, average, PaceLength.swim(swimUnit)),
        average.takeIf { rowing }
            ?.let { pacePerLength(ShareMetricKind.Pace500, it, PaceLength.Rowing500m) },
        numbers.maxSpeedMps.positive()?.let { speedMetric(ShareMetricKind.MaxSpeed, it, units) },
    )
}

private fun waveMetrics(numbers: SessionNumbers, units: UnitSystem): List<ShareMetric?> = listOf(
    waveCount(numbers.waves ?: 0),
    numbers.longestWaveMeters?.let {
        val longest = Format.elevationMeasure(it, units)
        ShareMetric(ShareMetricKind.LongestWave, longest.number, longest.unit.symbol)
    },
    numbers.activeSeconds.positive()
        ?.let { ShareMetric(ShareMetricKind.OnTheWater, clock(it)) },
)

internal fun waveCount(waves: Int): ShareMetric =
    ShareMetric(ShareMetricKind.Waves, Format.integer(waves), count = waves)

private fun Double?.positive(): Double? = this?.takeIf { it > 0.0 }

/** The large metric of a sport and the three beside it (the table in 3.2). */
private fun defaultKinds(
    sport: ShareSport,
    waves: Boolean,
    rowing: Boolean,
): Pair<ShareMetricKind, List<ShareMetricKind>> = when (sport) {
    ShareSport.WaterSport -> if (waves) {
        ShareMetricKind.Waves to
            listOf(
                ShareMetricKind.LongestWave,
                ShareMetricKind.MaxSpeed,
                ShareMetricKind.OnTheWater,
            )
    } else {
        ShareMetricKind.Duration to
            listOf(ShareMetricKind.MaxSpeed, ShareMetricKind.Distance, ShareMetricKind.AvgHr)
    }

    ShareSport.Run, ShareSport.Walk ->
        ShareMetricKind.Distance to
            listOf(ShareMetricKind.Duration, ShareMetricKind.AvgPace, ShareMetricKind.AvgHr)

    ShareSport.Hike ->
        ShareMetricKind.Distance to
            listOf(ShareMetricKind.Duration, ShareMetricKind.AvgPace, ShareMetricKind.ElevGain)

    ShareSport.Ride ->
        ShareMetricKind.Distance to
            listOf(ShareMetricKind.Duration, ShareMetricKind.AvgSpeed, ShareMetricKind.ElevGain)

    ShareSport.PoolSwim ->
        ShareMetricKind.Distance to
            listOf(ShareMetricKind.Duration, ShareMetricKind.Pace100, ShareMetricKind.Intervals)

    ShareSport.OpenWater ->
        ShareMetricKind.Distance to
            listOf(ShareMetricKind.Duration, ShareMetricKind.Pace100, ShareMetricKind.AvgHr)

    // Rowing (on the water or the machine): distance, time and the split, as the monitor.
    ShareSport.Other -> if (rowing) {
        ShareMetricKind.Distance to
            listOf(ShareMetricKind.Duration, ShareMetricKind.Pace500, ShareMetricKind.AvgHr)
    } else {
        ShareMetricKind.Duration to
            listOf(ShareMetricKind.Calories, ShareMetricKind.AvgHr, ShareMetricKind.MaxHr)
    }
}

/** Speed-type metrics that do not fit the sport are not offered for swapping. */
private fun unsuitableKinds(sport: ShareSport, rowing: Boolean): Set<ShareMetricKind> =
    when (sport) {
        ShareSport.Run, ShareSport.Walk, ShareSport.Hike -> setOf(
            ShareMetricKind.AvgSpeed,
            ShareMetricKind.Pace100,
        )

        ShareSport.PoolSwim, ShareSport.OpenWater -> setOf(
            ShareMetricKind.AvgPace,
            ShareMetricKind.AvgSpeed,
            ShareMetricKind.MaxSpeed,
        )

        ShareSport.Ride, ShareSport.WaterSport -> setOf(
            ShareMetricKind.AvgPace,
            ShareMetricKind.Pace100,
        )

        // Rowing reads its pace as the split, never per km or mile.
        ShareSport.Other -> if (rowing) {
            setOf(ShareMetricKind.Pace100, ShareMetricKind.AvgPace)
        } else {
            setOf(ShareMetricKind.Pace100)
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
): ShareMetric? {
    val m = meters?.takeIf { it > 0.0 } ?: return null
    if (swimUnit != null) {
        val length = Format.lengthMeasure(m, swimUnit)
        return ShareMetric(ShareMetricKind.Distance, length.number, length.unit.symbol)
    }
    if (m < units.shortDistanceBelowMeters) {
        val short = Format.elevationMeasure(m, units)
        return ShareMetric(ShareMetricKind.Distance, short.number, short.unit.symbol)
    }
    val value = units.distance(m)
    val digits = if (value >= 100) 0 else 2
    return ShareMetric(
        ShareMetricKind.Distance,
        Format.decimal(value, digits),
        units.distanceUnit.symbol,
    )
}

/** A pace of [mps] per [length] ([LengthPace]): `3:31 /100 m`, the split `2:05 /500 m`. */
private fun pacePerLength(kind: ShareMetricKind, mps: Double?, length: PaceLength): ShareMetric? =
    LengthPace.of(mps, length)?.let {
        ShareMetric(kind, clock(it.seconds), Format.paceLengthSymbol(length))
    }

/** A speed (m/s) as km/h or mph. */
private fun speedMetric(kind: ShareMetricKind, mps: Double, units: UnitSystem): ShareMetric {
    val speed = Format.speedMeasure(mps, units)
    return ShareMetric(kind, speed.number, speed.unit.symbol)
}

/** "6 × 100" m or yd when every pool interval has the same distance, else the interval count. */
internal fun intervals(fit: ActivityRuns?, unit: LengthUnit): ShareMetric? {
    val work = fit?.laps.orEmpty().filter {
        it.activeLengths.isNotEmpty() &&
            (it.distanceMeters ?: 0.0) > 0.0
    }
    if (work.size < 2) return null
    val first = work.first().distanceMeters!!
    return if (work.all { abs(it.distanceMeters!! - first) < 0.5 }) {
        val length = Format.lengthMeasure(first, unit)
        ShareMetric(
            ShareMetricKind.Intervals,
            "${Format.integer(work.size)} × ${length.number}",
            length.unit.symbol,
            work.size,
        )
    } else {
        ShareMetric(ShareMetricKind.Intervals, Format.integer(work.size), count = work.size)
    }
}
