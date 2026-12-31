// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.core.ui.chart.CurveSpan
import io.github.saltboard.core.ui.chart.curveTicks
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityStreams
import io.github.saltboard.data.model.HrZoneSource
import io.github.saltboard.data.model.HrZones
import kotlin.math.ceil
import kotlin.math.floor

/*
 * Activity charts and time in heart-rate zones from the FIT file (docs/ux-activity-extras.md 5).
 * Pure functions: which charts a sport gets, unit conversion, the pace axis, lap bands and the
 * zone table. The screen only draws what is built here.
 */

/** What a chart shows. */
enum class ChartMetric(val span: CurveSpan) {
    /** Minutes per km or mile; faster is higher (the Y axis is inverted). */
    Pace(CurveSpan.Pace),

    /** km/h or mph. */
    Speed(CurveSpan.Speed),

    /** m or ft above sea level. */
    Elevation(CurveSpan.Elevation),

    /** bpm. */
    HeartRate(CurveSpan.HeartRate),

    /** Steps per minute on foot, rpm on a bike. */
    Cadence(CurveSpan.Cadence),
}

/** The X axis of every chart of an activity. */
enum class ChartXAxis {
    /** km or mi from the start: runs, walks, hikes and rides with distance. */
    Distance,

    /** Minutes from the start: activities without a recorded distance. */
    Time,
}

/**
 * One chart: [series] (x in the axis unit, y in the display unit; pace in decimal minutes per km
 * or mile), its [yTicks] (clean m:ss steps for a pace, else steps a reader counts in), [invertY]
 * (pace: faster on top), the line breaks ([gapThreshold], x units) and the [min]/[avg]/[max]
 * summary in the display unit (for pace [min] is the fastest). [expanded] = open by default.
 */
data class ActivityChart(
    val metric: ChartMetric,
    val series: ChartSeries,
    val min: Double,
    val avg: Double,
    val max: Double,
    val expanded: Boolean,
    val yTicks: List<Double>,
    val invertY: Boolean = false,
    val gapThreshold: Double? = null,
)

/** One row of the zones card: zone 1..5, its bpm range, time (s) and share of the time in zones. */
data class HrZoneRow(
    val zone: Int,
    val lowBpm: Int,
    val highBpm: Int?,
    val seconds: Double,
    val fraction: Double,
)

/**
 * The time-in-zones card: [rows] from zone 1 to 5, where the zones come from ([source], with
 * [maxBpm] for the default zones), [belowSeconds] spent below zone 1 and whether the times are the
 * watch's own totals ([fromWatchTotals]) or counted from the records.
 */
data class HrZonesUi(
    val rows: List<HrZoneRow>,
    val source: HrZoneSource,
    val maxBpm: Int?,
    val belowSeconds: Double,
    val fromWatchTotals: Boolean,
)

/**
 * The charts of one scope (the whole activity or one lap): the [charts] in display order, the
 * shared [axis] and its [xMax], every other lap shaded ([lapBands], whole activity only), the
 * time in zones, whether an elevation chart was left out because the altitude is unreliable and
 * the cadence unit.
 */
data class ActivityChartsUi(
    val axis: ChartXAxis,
    val xMax: Double,
    val charts: List<ActivityChart>,
    val lapBands: List<ClosedFloatingPointRange<Double>> = emptyList(),
    val zones: HrZonesUi? = null,
    val elevationHidden: Boolean = false,
    /** Cadence is in steps per minute (on foot) rather than rpm (on a bike). */
    val footCadence: Boolean = true,
) {
    /** A heart-rate chart is here, so the screen leaves out its older details-based one. */
    val hasHeartRate: Boolean get() = charts.any { it.metric == ChartMetric.HeartRate }

    /** A speed chart is here (rides), so the screen leaves out its details-based one. */
    val hasSpeed: Boolean get() = charts.any { it.metric == ChartMetric.Speed }
}

/** The whole-activity charts and those of each selectable lap, by lap number. */
data class ScopedCharts(val session: ActivityChartsUi, val byScope: Map<Int, ActivityChartsUi>) {
    /** Charts of scope [number] (null = whole activity); null when that lap has none. */
    fun forScope(number: Int?): ActivityChartsUi? = if (number == null) session else byScope[number]

    /**
     * The pace and the speed chart of the whole activity name its average speed [mps] (m/s), the
     * one its stats show, instead of the average of their points; without one nothing changes.
     */
    fun withAverageSpeed(mps: Double?, units: UnitSystem): ScopedCharts {
        if (mps == null) return this
        val named = session.charts.map {
            when (it.metric) {
                ChartMetric.Pace -> it.copy(avg = units.paceSeconds(mps) / 60.0)
                ChartMetric.Speed -> it.copy(avg = units.speed(mps))
                else -> it
            }
        }
        return copy(session = session.copy(charts = named))
    }
}

/** A lap's wall-clock window (Unix epoch s) and number, for bands and lap scopes. */
data class LapWindow(val number: Int, val startEpochSeconds: Long, val endEpochSeconds: Long)

/** Which charts a sport gets, in order, and which are open by default. */
internal data class ChartPlan(
    val metrics: List<Pair<ChartMetric, Boolean>>,
    val footCadence: Boolean,
)

/**
 * Below this speed (m/s) someone on foot is standing, not moving: no pace (it would be ~40 min/km).
 */
internal const val MIN_FOOT_SPEED_MPS = 0.4

/** Below this speed (m/s) a bike is standing. */
internal const val MIN_BIKE_SPEED_MPS = 1.0

/** The pace axis covers the 2nd to 98th percentile, so a few GPS-slow seconds don't squash it. */
private const val PACE_LOW_PERCENTILE = 0.02
private const val PACE_HIGH_PERCENTILE = 0.98

/** Clean pace axis steps (s). */
private val PACE_STEPS_S = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120, 300, 600)

/** Distance jumps over this (m) between two points are lost signal: the line breaks there. */
private const val DISTANCE_GAP_M = 250.0

object ActivityCharts {
    /**
     * The chart plan for [typeKey] (docs/ux-activity-extras.md 5.1); empty for sports that get no
     * FIT charts (water sports, swims, strength: their HR and speed cards stay as they are, and
     * only the time in zones is added).
     */
    internal fun planFor(typeKey: String?): ChartPlan {
        val key = typeKey.orEmpty().lowercase()
        val indoor = "indoor" in key || "virtual" in key || "treadmill" in key
        return when (LapSport.of(typeKey)) {
            LapSport.Run -> ChartPlan(
                listOfNotNull(
                    ChartMetric.Pace to true,
                    ChartMetric.HeartRate to true,
                    // Trail runs are about the climbs: their elevation opens by default.
                    if (indoor) null else ChartMetric.Elevation to ("trail" in key),
                    ChartMetric.Cadence to false,
                ),
                footCadence = true,
            )

            LapSport.Treadmill -> ChartPlan(
                listOf(
                    ChartMetric.Pace to true,
                    ChartMetric.HeartRate to true,
                    ChartMetric.Cadence to false,
                ),
                footCadence = true,
            )

            LapSport.WalkHike -> {
                val hike = "hik" in key || "mountaineer" in key
                ChartPlan(
                    if (hike) {
                        listOf(
                            ChartMetric.Elevation to true,
                            ChartMetric.HeartRate to true,
                            ChartMetric.Pace to false,
                            ChartMetric.Cadence to false,
                        )
                    } else {
                        listOfNotNull(
                            ChartMetric.Pace to true,
                            ChartMetric.HeartRate to true,
                            if (indoor) null else ChartMetric.Elevation to false,
                            ChartMetric.Cadence to false,
                        )
                    },
                    footCadence = true,
                )
            }

            LapSport.Cycling -> ChartPlan(
                listOfNotNull(
                    ChartMetric.Speed to true,
                    ChartMetric.HeartRate to true,
                    if (indoor) null else ChartMetric.Elevation to false,
                    ChartMetric.Cadence to false,
                ),
                footCadence = false,
            )

            // Zones only: water sports and swims keep their HR and speed cards.
            else -> ChartPlan(emptyList(), footCadence = false)
        }
    }

    /**
     * The charts of [typeKey] for the whole activity and each selectable lap in [laps] (by
     * number); [bandLaps] are every lap in order (rest steps too) for the shading. Null when
     * there is no chart and no time in zones. [elevationUnreliable] leaves the elevation chart out
     * (the watch recorded invalid altitude: docs/ux-activity-extras.md 2.1).
     */
    fun build(
        typeKey: String?,
        streams: ActivityStreams?,
        zones: HrZones?,
        laps: List<LapWindow>,
        units: UnitSystem,
        elevationUnreliable: Boolean,
        bandLaps: List<LapWindow> = laps,
    ): ScopedCharts? {
        val plan = planFor(typeKey)
        if (streams == null || streams.size < 2) {
            // Zones need no stream when the watch wrote its own totals.
            val only = zonesUi(zones) ?: return null
            return ScopedCharts(
                ActivityChartsUi(ChartXAxis.Time, 0.0, emptyList(), zones = only),
                emptyMap(),
            )
        }
        val session = buildScope(
            plan,
            streams,
            fromEpoch = null,
            units,
            elevationUnreliable,
            bandLaps,
            zonesUi(zones),
        ) ?: return null
        val byScope = laps.mapNotNull { lap ->
            val window = streams.window(lap.startEpochSeconds, lap.endEpochSeconds)
            val lapZones = zones?.let {
                zonesUi(it.copy(seconds = emptyList()), countedFrom = window)
            }
            buildScope(
                plan,
                window,
                fromEpoch = lap.startEpochSeconds,
                units,
                elevationUnreliable,
                emptyList(),
                lapZones,
            )?.let { lap.number to it }
        }.toMap()
        return ScopedCharts(session, byScope)
    }

    private fun buildScope(
        plan: ChartPlan,
        streams: ActivityStreams,
        fromEpoch: Long?,
        units: UnitSystem,
        elevationUnreliable: Boolean,
        laps: List<LapWindow>,
        zones: HrZonesUi?,
    ): ActivityChartsUi? {
        if (streams.size < 2) return null
        val distances = streams.distanceMeters.filterNotNull()
        val axis = if (distances.size >= 2 && distances.max() - distances.min() > 0.0) {
            ChartXAxis.Distance
        } else {
            ChartXAxis.Time
        }
        val x0Meters = fromEpoch?.let { streams.distanceAt(it) }
            ?: streams.distanceMeters.firstOrNull { it != null }
            ?: 0.0
        val x0Seconds = fromEpoch?.let { it - streams.startEpochSeconds }?.toDouble() ?: 0.0
        val xs: List<Double?> = streams.seconds.indices.map { i ->
            when (axis) {
                ChartXAxis.Distance -> streams.distanceMeters[i]?.let {
                    units.distance((it - x0Meters).coerceAtLeast(0.0))
                }

                ChartXAxis.Time -> (streams.seconds[i] - x0Seconds).coerceAtLeast(0.0) / 60.0
            }
        }
        val gap = when (axis) {
            ChartXAxis.Distance -> units.distance(DISTANCE_GAP_M)
            ChartXAxis.Time -> (ActivityStreams.MAX_GAP_S + streams.stepSeconds) / 60.0
        }
        val minSpeed = if (plan.footCadence) MIN_FOOT_SPEED_MPS else MIN_BIKE_SPEED_MPS
        var hidden = false
        val charts = plan.metrics.mapNotNull { (metric, expanded) ->
            val ys: List<Double?> = when (metric) {
                ChartMetric.Pace -> streams.speedMps.map { s ->
                    s?.takeIf { it >= minSpeed }?.let { units.paceSeconds(it) / 60.0 }
                }

                ChartMetric.Speed -> streams.speedMps.map { s -> s?.let { units.speed(it) } }

                ChartMetric.Elevation -> {
                    if (elevationUnreliable && streams.altitudeMeters.any { it != null }) {
                        hidden = true
                        return@mapNotNull null
                    }
                    streams.altitudeMeters.map { a -> a?.let { units.short(it) } }
                }

                ChartMetric.HeartRate -> streams.heartRate.map { it?.toDouble() }

                ChartMetric.Cadence -> streams.cadence.map { c ->
                    c?.let { if (plan.footCadence) it * 2 else it }
                }
            }
            chartOf(metric, xs, ys, expanded, gap)
        }
        if (charts.isEmpty() && zones == null) return null
        val xMax = xs.filterNotNull().maxOrNull() ?: 0.0
        val bands = if (fromEpoch == null) lapBands(laps, streams, axis, units) else emptyList()
        return ActivityChartsUi(axis, xMax, charts, bands, zones, hidden, plan.footCadence)
    }

    /** A chart of the non-null (x, y) pairs; null below 2 points or a flat zero series. */
    internal fun chartOf(
        metric: ChartMetric,
        xs: List<Double?>,
        ys: List<Double?>,
        expanded: Boolean,
        gap: Double,
    ): ActivityChart? {
        val pairs = xs.indices.mapNotNull { i ->
            val x = xs[i] ?: return@mapNotNull null
            val y = ys.getOrNull(i) ?: return@mapNotNull null
            x to y
        }
        if (pairs.size < 2) return null
        val values = pairs.map { it.second }
        if (values.all { it == 0.0 }) return null
        return if (metric == ChartMetric.Pace) {
            val lo = percentile(values, PACE_LOW_PERCENTILE)
            val hi = percentile(values, PACE_HIGH_PERCENTILE)
            val shown = metric.span.around(lo, hi)
            val ticks = paceTicks(shown.start, shown.endInclusive)
            val clamped = values.map { it.coerceIn(ticks.first(), ticks.last()) }
            // Average pace = pace of the average speed, not the average of paces.
            val avg = 1.0 / values.map { 1.0 / it }.average()
            ActivityChart(
                metric = metric,
                series = ChartSeries(pairs.map { it.first }, clamped),
                min = lo,
                avg = avg,
                max = hi,
                expanded = expanded,
                yTicks = ticks,
                invertY = true,
                gapThreshold = gap,
            )
        } else {
            ActivityChart(
                metric = metric,
                series = ChartSeries(pairs.map { it.first }, values),
                min = values.min(),
                avg = values.average(),
                max = values.max(),
                expanded = expanded,
                yTicks = curveTicks(values.min(), values.max(), metric.span),
                gapThreshold = gap,
            )
        }
    }

    /**
     * Three clean pace ticks (decimal minutes) covering [lo]..[hi]: the smallest step of
     * [PACE_STEPS_S] whose two intervals cover the range, starting at a multiple of the step
     * (of 15 s for steps of 30 s and more, so 6:12 to 4:30 gets 4:30, 5:30, 6:30 rather than
     * 4:00, 6:00, 8:00).
     */
    fun paceTicks(lo: Double, hi: Double): List<Double> {
        val loS = lo * 60
        val hiS = maxOf(hi * 60, loS + 1)
        for (step in PACE_STEPS_S) {
            val base = if (step >= 30) 15 else step
            val start = floor(loS / base) * base
            if (start + 2 * step >= hiS) return (0..2).map { (start + it * step) / 60.0 }
        }
        val step = ceil((hiS - loS) / 2 / 600) * 600
        val start = floor(loS / 60) * 60
        return (0..2).map { (start + it * step) / 60.0 }
    }

    /** The [p] quantile (0..1) of [values], nearest rank. */
    internal fun percentile(values: List<Double>, p: Double): Double {
        val sorted = values.sorted()
        val index = (p * (sorted.size - 1)).let { Math.round(it).toInt() }
        return sorted[index.coerceIn(0, sorted.lastIndex)]
    }

    /**
     * Every other lap (the 2nd, 4th, ...) as an X range, so lap boundaries read without vertical
     * lines; empty for fewer than 2 laps.
     */
    internal fun lapBands(
        laps: List<LapWindow>,
        streams: ActivityStreams,
        axis: ChartXAxis,
        units: UnitSystem,
    ): List<ClosedFloatingPointRange<Double>> {
        if (laps.size < 2) return emptyList()
        val x0 = streams.distanceMeters.firstOrNull { it != null } ?: 0.0
        fun x(epoch: Long): Double? = when (axis) {
            ChartXAxis.Distance -> streams.distanceAt(epoch)?.let { units.distance(it - x0) }
            ChartXAxis.Time -> (epoch - streams.startEpochSeconds) / 60.0
        }
        return laps.sortedBy { it.startEpochSeconds }
            .filterIndexed { i, _ -> i % 2 == 1 }
            .mapNotNull { lap ->
                val a = x(lap.startEpochSeconds) ?: return@mapNotNull null
                val b = x(lap.endEpochSeconds) ?: return@mapNotNull null
                if (b > a) a..b else null
            }
    }

    /**
     * The zones card of [zones]: its own times, or (with [countedFrom]) the times counted from
     * the chart points of one lap. Null without zones or without any time in them.
     */
    fun zonesUi(zones: HrZones?, countedFrom: ActivityStreams? = null): HrZonesUi? {
        if (zones == null || zones.lowBpm.size != 5) return null
        val counted = countedFrom?.let { secondsInZones(it, zones.lowBpm) }
        val seconds = counted?.drop(1) ?: zones.seconds
        val below = counted?.get(0) ?: zones.belowSeconds
        if (seconds.size != 5) return null
        val total = seconds.sum()
        if (total <= 0.0) return null
        val rows = (0 until 5).map { k ->
            HrZoneRow(
                zone = k + 1,
                lowBpm = zones.lowBpm[k],
                highBpm = if (k < 4) zones.lowBpm[k + 1] - 1 else zones.maxBpm,
                seconds = seconds[k],
                fraction = seconds[k] / total,
            )
        }
        return HrZonesUi(
            rows = rows,
            source = zones.source,
            maxBpm = zones.maxBpm,
            belowSeconds = below,
            fromWatchTotals = counted == null && zones.fromWatchTotals,
        )
    }

    /**
     * Seconds per zone from chart points (index 0 = below zone 1): each point stands for the
     * time to the next one, at most [ActivityStreams.stepSeconds] (a pause counts for nothing).
     */
    internal fun secondsInZones(streams: ActivityStreams, lowBpm: List<Int>): List<Double> {
        val out = DoubleArray(6)
        for (i in 0 until streams.size) {
            val hr = streams.heartRate[i] ?: continue
            val next = streams.seconds.getOrNull(i + 1)
            val dt = if (next == null) {
                streams.stepSeconds
            } else {
                (next - streams.seconds[i]).coerceAtMost(streams.stepSeconds)
            }
            if (dt <= 0) continue
            out[HrZones.zoneOf(hr, lowBpm)] += dt.toDouble()
        }
        return out.toList()
    }
}

/**
 * Heart rate (bpm) against minutes from the start, from the FIT streams: the heart-rate card of
 * sports without FIT charts when the activity details have none. Null below 2 points.
 */
fun fitHeartRateSeries(streams: ActivityStreams?): ChartSeries? {
    val s = streams ?: return null
    val pairs = s.seconds.indices.mapNotNull { i ->
        s.heartRate[i]?.let { s.seconds[i] / 60.0 to it.toDouble() }
    }
    if (pairs.size < 2) return null
    return ChartSeries(pairs.map { it.first }, pairs.map { it.second })
}

/**
 * Speed (km/h or mph) against minutes from the start, from the FIT streams; like
 * [fitHeartRateSeries].
 */
fun fitSpeedSeries(streams: ActivityStreams?, units: UnitSystem): ChartSeries? {
    val s = streams ?: return null
    val pairs = s.seconds.indices.mapNotNull { i ->
        s.speedMps[i]?.let { s.seconds[i] / 60.0 to units.speed(it) }
    }
    if (pairs.size < 2 || pairs.none { it.second > 0.0 }) return null
    return ChartSeries(pairs.map { it.first }, pairs.map { it.second })
}

/**
 * The FIT [streams] stand-in for [windowSeries]: heart rate ([ActivityDetails.KEY_HEART_RATE]) or
 * speed ([ActivityDetails.KEY_SPEED]) inside [windowMs] (epoch ms), against minutes since its
 * start, values times [scale]. Null for any other key, without streams or below 2 points.
 */
fun fitWindowSeries(
    streams: ActivityStreams?,
    yKey: String,
    windowMs: LongRange,
    scale: Double,
    positiveOnly: Boolean,
): ChartSeries? {
    val s = streams ?: return null
    val values: List<Double?> = when (yKey) {
        ActivityDetails.KEY_HEART_RATE -> s.heartRate.map { it?.toDouble() }
        ActivityDetails.KEY_SPEED -> s.speedMps
        else -> return null
    }
    val pairs = s.seconds.indices.mapNotNull { i ->
        val y = values.getOrNull(i) ?: return@mapNotNull null
        val epochMs = (s.startEpochSeconds + s.seconds[i]) * 1000.0
        (epochMs to y).takeIf {
            inWindow(epochMs, y, windowMs.first, windowMs.last, positiveOnly)
        }
    }
    return windowChart(pairs, windowMs.first, scale)
}
