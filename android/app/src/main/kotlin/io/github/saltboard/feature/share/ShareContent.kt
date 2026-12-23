// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.metric.LengthPace
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.metric.isRowing
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.SceneClassifier
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.GarminProductNames
import io.github.saltboard.data.fit.GarminProducts
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong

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

/**
 * Everything the share image needs from one activity (3.2): overline parts, hero and secondary metrics, the GPS
 * track, the wakesurf run starts and the attribution. The start time is deliberately absent: date only (3.3).
 */
data class ShareContent(
    val title: String?,
    val typeKey: String,
    val sport: ShareSport,
    val date: LocalDate?,
    val place: String?,
    val hero: ShareMetric?,
    /** Secondary metrics in default order: the first three are shown, the rest can be swapped in. */
    val metrics: List<ShareMetric>,
    val track: List<LatLon>,
    val runStarts: List<LatLon>,
    val deviceModel: String?,
    val notFromGarmin: Boolean,
    val sweatMl: Double?,
    /** Units of every metric above and of the sweat line (docs/ux-units.md 5). */
    val units: UnitSystem = UnitSystem.Metric,
    /**
     * Where the activity happened, as a scene setting (docs/ux-art.md §7): worked out on the
     * phone from the start point, date and elevation; the coordinates never leave the device.
     */
    val sceneSetting: SceneSetting = SceneSetting.Tropical,
) {
    val hasTrack: Boolean get() = track.size >= 2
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

/**
 * Builds the share content; [fit] adds the device model (named by [productNames]), wakesurf runs,
 * pool intervals and the track when [details] have none. The image follows the units setting
 * ([units]), like the screens; a swim follows its pool ([ActivityRuns.swimUnit]).
 */
fun buildShareContent(
    activity: Activity,
    details: ActivityDetails?,
    fit: ActivityRuns?,
    units: UnitSystem = UnitSystem.Metric,
    productNames: GarminProductNames = GarminProducts,
): ShareContent {
    val s = activity.summaryDTO ?: ActivitySummary()
    val sport = ShareSport.of(activity.typeKey)
    val swim = sport == ShareSport.PoolSwim || sport == ShareSport.OpenWater
    val swimUnit = ActivityRuns.swimUnit(activity.typeKey, fit)
    val moving = s.averageMovingSpeed?.takeIf { it > 0.0 } ?: s.averageSpeed?.takeIf { it > 0.0 }
    val runs = fit?.runs.orEmpty()
    val rowing = isRowing(activity.typeKey)

    val all = mutableMapOf<ShareMetricKind, ShareMetric>()
    fun put(metric: ShareMetric?) {
        if (metric != null) all[metric.kind] = metric
    }
    put(distanceMetric(s.distance, swimUnit.takeIf { swim }, units))
    put(s.duration?.takeIf { it > 0.0 }?.let { ShareMetric(ShareMetricKind.Duration, clock(it)) })
    put(
        moving?.let {
            val pace = clock(units.paceSeconds(it))
            ShareMetric(ShareMetricKind.AvgPace, pace, units.paceUnit.symbol)
        },
    )
    put(moving?.let { speedMetric(ShareMetricKind.AvgSpeed, it, units) })
    put(pacePerLength(ShareMetricKind.Pace100, moving, PaceLength.swim(swimUnit)))
    if (rowing) put(pacePerLength(ShareMetricKind.Pace500, moving, PaceLength.Rowing500m))
    put(
        s.averageHR?.takeIf {
            it > 0.0
        }?.let { ShareMetric(ShareMetricKind.AvgHr, Format.integer(it), Format.bpmSymbol()) },
    )
    put(
        s.maxHR?.takeIf {
            it > 0.0
        }?.let { ShareMetric(ShareMetricKind.MaxHr, Format.integer(it), Format.bpmSymbol()) },
    )
    put(
        // Never share an elevation the watch recorded wrongly
        // (ActivitySummary.elevationUnreliable).
        s.elevationGain?.takeIf {
            it > 0.0 && !swim && sport != ShareSport.WaterSport && !s.elevationUnreliable
        }
            ?.let {
                val gain = Format.elevationMeasure(it, units)
                ShareMetric(ShareMetricKind.ElevGain, gain.number, gain.unit.symbol)
            },
    )
    put(
        s.calories?.takeIf {
            it > 0.0
        }?.let { ShareMetric(ShareMetricKind.Calories, Format.integer(it), Format.kcalSymbol()) },
    )
    put(
        s.maxSpeed?.takeIf {
            it > 0.0
        }?.let { speedMetric(ShareMetricKind.MaxSpeed, it, units) },
    )
    if (runs.isNotEmpty()) {
        put(ShareMetric(ShareMetricKind.Waves, Format.integer(runs.size), count = runs.size))
        put(
            fit?.longest?.distanceMeters?.let {
                val longest = Format.elevationMeasure(it, units)
                ShareMetric(ShareMetricKind.LongestWave, longest.number, longest.unit.symbol)
            },
        )
        put(
            fit?.maxSpeed?.takeIf {
                it > 0.0
            }?.let { speedMetric(ShareMetricKind.MaxSpeed, it, units) },
        )
        put(
            fit?.activeSeconds?.takeIf {
                it > 0.0
            }?.let { ShareMetric(ShareMetricKind.OnTheWater, clock(it)) },
        )
    }
    if (sport == ShareSport.PoolSwim) put(intervals(fit, swimUnit))

    val (heroKind, defaults) = when (sport) {
        ShareSport.WaterSport -> if (runs.isNotEmpty()) {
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
    val hero = all[heroKind] ?: all[ShareMetricKind.Duration]
    // Speed-type metrics that do not fit the sport are not offered for swapping.
    val unsuitable = when (sport) {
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
    val order = defaults + ShareMetricKind.entries.filter { it !in defaults }
    val metrics = order.filter { it != hero?.kind && it !in unsuitable }.mapNotNull { all[it] }

    // The details' polyline, else the FIT file's positions (#221).
    val track = ActivityRuns.trackOf(details, fit).mapNotNull { p ->
        val lat = p.lat ?: return@mapNotNull null
        val lon = p.lon ?: return@mapNotNull null
        if (p.valid == false) null else lat to lon
    }
    // The start point (or the track's first point) picks the local scene, on the phone only.
    val start = s.startLatitude?.let { lat -> s.startLongitude?.let { lat to it } }
        ?: track.firstOrNull()
    val sceneSetting = SceneClassifier.classify(
        lat = start?.first,
        lon = start?.second,
        date = s.startLocalDateTime?.toLocalDate(),
        elevationM = s.minElevation?.takeIf { !s.elevationUnreliable },
        motif = SportMotif.fromTypeKey(activity.typeKey),
    )
    val notFromGarmin =
        activity.metadataDTO?.manufacturer?.let { !it.equals("GARMIN", ignoreCase = true) } ?: false
    return ShareContent(
        title = activity.activityName,
        typeKey = activity.typeKey,
        sport = sport,
        date = s.startLocalDateTime?.toLocalDate(),
        place = activity.locationName?.takeIf { it.isNotBlank() },
        hero = hero,
        metrics = metrics,
        track = track,
        runStarts = runs.mapNotNull { r ->
            r.lats.firstOrNull()?.let { lat -> lat to r.lons.first() }
        },
        deviceModel = if (notFromGarmin) null else fit?.device?.modelName(productNames),
        notFromGarmin = notFromGarmin,
        sweatMl = s.waterEstimated?.takeIf { it > 0.0 },
        units = units,
        sceneSetting = sceneSetting,
    )
}

/** A pace of [mps] per [length] ([LengthPace]): `3:31 /100 m`, the split `2:05 /500 m`. */
private fun pacePerLength(
    kind: ShareMetricKind,
    mps: Double?,
    length: PaceLength,
): ShareMetric? =
    LengthPace.of(mps, length)?.let {
        ShareMetric(kind, clock(it.seconds), Format.paceLengthSymbol(length))
    }

/** A speed (m/s) as km/h or mph. */
private fun speedMetric(kind: ShareMetricKind, mps: Double, units: UnitSystem): ShareMetric {
    val speed = Format.speedMeasure(mps, units)
    return ShareMetric(kind, speed.number, speed.unit.symbol)
}

/** "6 × 100" m or yd when every pool interval has the same distance, else the interval count. */
private fun intervals(fit: ActivityRuns?, unit: LengthUnit): ShareMetric? {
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
