// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.metric.isRowing
import io.github.saltboard.core.ui.chart.SPAN_TOLERANCE
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityLap
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ElevationProfile
import kotlin.math.abs
import kotlin.math.ceil

/*
 * Laps, splits and intervals of an activity (docs/ux-activity-extras.md 2): which segments a sport shows, the
 * table columns, the "fastest" and stub rules and the diverging-bar chart. Pure Kotlin without Android or R, so it
 * is unit-tested on the JVM. Units: meters, seconds, m/s; chart values in the axis unit ([LapAxis]).
 */

/** Sport family that decides the segments (docs/ux-activity-extras.md 2.2). */
enum class LapSport {
    Run,
    Treadmill,
    WalkHike,
    Cycling,
    PoolSwim,
    OpenWater,

    /** Rowing on the water or on a machine: laps (often 500 m) by their split. */
    Rowing,
    Other,
    ;

    companion object {
        /** Maps a Garmin `typeKey` (e.g. `trail_running`, `lap_swimming`, `virtual_ride`) to its family. */
        fun of(typeKey: String?): LapSport {
            val k = typeKey.orEmpty().lowercase()
            return when {
                "open_water" in k -> OpenWater
                "swim" in k -> PoolSwim
                "treadmill" in k || "indoor_run" in k -> Treadmill
                "run" in k -> Run
                "hik" in k || "walk" in k || "mountaineer" in k -> WalkHike
                "cycl" in k || "bik" in k || "ride" in k -> Cycling
                isRowing(k) -> Rowing
                else -> Other
            }
        }
    }
}

/** Card title: "Laps", "Splits" (computed per km or mile) or "Intervals" (pools, workouts). */
enum class LapCardKind { Laps, Splits, Intervals }

/**
 * Table layout (docs/ux-activity-extras.md 2.5), chosen so nothing is shown twice:
 * [UniformPace] Lap · Pace · vs avg · Avg HR; [MixedPace] Lap · Dist. · Time · Pace · Avg HR;
 * [Cycling] Lap · Dist. · Time · km/h · Avg W; [WalkHike] km · Time · Elev. ↑/↓ · Avg HR;
 * [Pool] Interval · Time · vs avg · SWOLF (+ lengths); [Workout] Step · Dist. · Time · Pace.
 */
enum class LapColumns { UniformPace, MixedPace, Cycling, WalkHike, Pool, Workout }

/**
 * Unit of the chart and the "vs avg" column: seconds per km or mile ([Pace]), km/h or mph
 * ([Speed]) in the user's units, or seconds per a fixed length ([per]): per 100 m or 100 yd for
 * swims, by the pool's unit or, in open water, the user's ([PacePer100m], [PacePer100yd]), per
 * 500 m for rowing in both unit systems ([PacePer500m], the split).
 */
enum class LapAxis(val per: PaceLength? = null) {
    Pace,
    Speed,
    PacePer100m(PaceLength.Swim100m),
    PacePer100yd(PaceLength.Swim100yd),
    PacePer500m(PaceLength.Rowing500m),
    ;

    /** Lower is faster for paces, higher for speed. */
    val lowerIsFaster: Boolean get() = this != Speed

    /** A speed (m/s) in this unit and [units]; null for missing or non-positive speed. */
    fun of(speed: Double?, units: UnitSystem = UnitSystem.Metric): Double? {
        val v = speed?.takeIf { it > 0.0 } ?: return null
        return when (this) {
            Pace -> units.paceSeconds(v)
            Speed -> units.speed(v)
            PacePer100m, PacePer100yd, PacePer500m -> per?.let { it.meters / v }
        }
    }

    /**
     * Chart span step: the half-height is rounded up to a multiple of it (15 s per km or mile,
     * 1 km/h or mph, 2 s/100 m or yd, 5 s/500 m).
     */
    val spanStep: Double
        get() = when (this) {
            Pace -> 15.0
            Speed -> 1.0
            PacePer100m, PacePer100yd -> 2.0
            PacePer500m -> 5.0
        }
}

/** What a segment is: work (a lap, a work step, a pool interval) or one of the grey kinds. */
enum class SegmentRole {
    Work,
    Rest,
    WarmUp,
    CoolDown,
    Recovery,
    ;

    val isWork: Boolean get() = this == Work
}

/** One pool length of an interval: its time (s), stroke (FIT `swim_stroke`) and SWOLF. */
data class LengthRow(val number: Int, val seconds: Double?, val stroke: Int?, val swolf: Int?)

/**
 * One row of the laps card. [number] is the selectable ordinal (chips "1".."n", scope "Lap 3 of 9"); null for
 * rows that cannot be selected (pool rests, non-work workout steps). [stepOrdinal] counts work steps for
 * "1 · Run". [vsAverage] = lap value - average in the axis unit (negative = faster for paces).
 */
data class LapSegment(
    val index: Int,
    val number: Int?,
    val role: SegmentRole,
    val stepName: String?,
    val stepOrdinal: Int?,
    val distanceMeters: Double?,
    val seconds: Double?,
    val speed: Double?,
    val avgHr: Int?,
    val maxHr: Int?,
    val ascent: Int?,
    val descent: Int?,
    val power: Int?,
    val calories: Int?,
    val swolf: Int?,
    val lengths: List<LengthRow>,
    val isStub: Boolean,
    val isFastest: Boolean,
    val vsAverage: Double?,
    val startEpochSeconds: Long?,
    val endEpochSeconds: Long?,
    val lats: List<Double>,
    val lons: List<Double>,
) {
    val isSelectable: Boolean get() = number != null
}

/**
 * The laps card of an activity. [averageSpeed] (m/s) is the zero line of the chart; [autoLapMeters] is set for
 * uniform auto laps ("Auto lap every 1 km"); [computed] = per-km (or per-mile) splits from GPS,
 * not laps from the watch; [repeatMeters] = the common distance of all work intervals
 * ("6 × 100 m") or null. [units] is the unit system of the pace or speed axis and the computed
 * split length (docs/ux-units.md 4).
 */
data class LapsModel(
    val sport: LapSport,
    val kind: LapCardKind,
    val columns: LapColumns,
    val axis: LapAxis,
    val segments: List<LapSegment>,
    val averageSpeed: Double?,
    val autoLapMeters: Double?,
    val computed: Boolean,
    val poolLengthMeters: Double?,
    val hasPower: Boolean,
    val repeatMeters: Double?,
    /** Elevation profile drawn behind the bars (hike, trail run); null otherwise. */
    val elevation: ElevationProfile?,
    val units: UnitSystem = UnitSystem.Metric,
) {
    val selectable: List<LapSegment> get() = segments.filter { it.isSelectable }
    val workCount: Int get() = segments.count { it.role.isWork }
    val fastest: LapSegment? get() = segments.firstOrNull { it.isFastest }

    /** Average in the axis unit (e.g. 504 s/km); null without an average speed. */
    val averageValue: Double? get() = axis.of(averageSpeed, units)

    fun segment(number: Int?): LapSegment? = number?.let { n ->
        segments.firstOrNull {
            it.number ==
                n
        }
    }
}

/** Segments under 50% of the median lap distance are stubs: drawn dashed, never "Fastest", not setting the span. */
const val STUB_FRACTION = 0.5

/** Laps of the same distance within this fraction count as uniform auto laps. */
private const val UNIFORM_TOLERANCE = 0.01

/** Every lap of a structured workout carries one of these FIT intensities besides active (0) / interval (5). */
private val STEP_INTENSITIES = setOf(1, 2, 3, 4)

private fun roleOf(intensity: Int?): SegmentRole = when (intensity) {
    1 -> SegmentRole.Rest
    2 -> SegmentRole.WarmUp
    3 -> SegmentRole.CoolDown
    4 -> SegmentRole.Recovery
    else -> SegmentRole.Work
}

/** A structured workout: laps linked to workout steps, or carrying warm-up/rest/recovery/cool-down intensities. */
fun isWorkout(laps: List<ActivityLap>): Boolean =
    laps.any { it.stepIndex != null } || laps.any { it.intensity in STEP_INTENSITIES }

/**
 * The laps card for an activity of [typeKey], or null when the sport shows none (docs/ux-activity-extras.md 2.2):
 * activities with wakesurf runs (they have their own card), sports without laps, or fewer than 2 segments.
 */
fun buildLapsModel(
    typeKey: String?,
    fit: ActivityRuns?,
    units: UnitSystem = UnitSystem.Metric,
): LapsModel? {
    if (fit == null || fit.runs.isNotEmpty()) return null
    val sport = LapSport.of(typeKey)
    val laps = fit.laps
    val workout = sport != LapSport.PoolSwim && laps.size >= 2 && isWorkout(laps)
    val useSplits =
        laps.size < 2 && sport in setOf(LapSport.Run, LapSport.Treadmill, LapSport.WalkHike)
    val source = when {
        useSplits -> if (units == UnitSystem.Imperial) fit.mileSplits else fit.kmSplits
        laps.size >= 2 && (workout || sport != LapSport.Other) -> laps
        else -> emptyList()
    }
    if (source.size < 2) return null

    val axis = when {
        sport == LapSport.PoolSwim || sport == LapSport.OpenWater ->
            when (ActivityRuns.swimUnit(typeKey, fit, units)) {
                LengthUnit.Meters -> LapAxis.PacePer100m
                LengthUnit.Yards -> LapAxis.PacePer100yd
            }

        sport == LapSport.Rowing -> LapAxis.PacePer500m

        sport == LapSport.Cycling -> LapAxis.Speed

        else -> LapAxis.Pace
    }
    val pool = sport == LapSport.PoolSwim
    val raw = source.map { lap -> rawSegment(lap, pool, workout, fit.poolLengthMeters) }
    val work = raw.filter { it.role.isWork }
    if (pool && work.size < 2) return null

    // Stubs: shorter than half the median distance of the work laps.
    val workDistances = work.mapNotNull { it.distance?.takeIf { d -> d > 0.0 } }.sorted()
    val median = if (workDistances.isEmpty()) null else workDistances[workDistances.size / 2]
    fun isStub(r: RawSegment): Boolean =
        r.role.isWork && median != null && (r.distance ?: 0.0) < median * STUB_FRACTION

    // Zero line: all distance over all time, rest rows excluded.
    val moving = raw.filter {
        it.role != SegmentRole.Rest && (it.distance ?: 0.0) > 0.0 &&
            (it.seconds ?: 0.0) > 0.0
    }
    val averageSpeed = if (moving.isEmpty()) {
        null
    } else {
        moving.sumOf { it.distance!! } /
            moving.sumOf { it.seconds!! }
    }
    val averageValue = axis.of(averageSpeed, units)

    val candidates = raw.filter { it.role.isWork && !isStub(it) && it.speed != null }
    // Laps that all read the same have no fastest one, whatever the hidden decimals say.
    val read = candidates.mapNotNull { r -> axis.of(r.speed, units)?.let { axisText(axis, it) } }
    val fastestIndex = candidates.takeIf { read.distinct().size > 1 }
        ?.maxByOrNull { it.speed!! }?.index

    val selectableAll = !pool && !workout
    var number = 0
    var stepOrdinal = 0
    val segments = raw.map { r ->
        val selectable = selectableAll || r.role.isWork
        val value = axis.of(r.speed, units)
        LapSegment(
            index = r.index,
            number = if (selectable) ++number else null,
            role = r.role,
            stepName = r.lap.stepName,
            stepOrdinal = if (workout && r.role.isWork) ++stepOrdinal else null,
            distanceMeters = r.distance,
            seconds = r.seconds,
            speed = r.speed,
            avgHr = r.lap.avgHr,
            maxHr = r.lap.maxHr,
            ascent = r.lap.ascentMeters,
            descent = r.lap.descentMeters,
            power = r.lap.avgPower,
            calories = r.lap.calories?.takeIf { it > 0 },
            swolf = r.lap.swolf,
            lengths = r.lap.activeLengths.mapIndexed { i, l ->
                LengthRow(i + 1, l.timerSeconds, l.stroke, l.swolf)
            },
            isStub = isStub(r),
            isFastest = r.index == fastestIndex,
            vsAverage = if (value != null && averageValue != null &&
                r.role.isWork
            ) {
                value - averageValue
            } else {
                null
            },
            startEpochSeconds = r.lap.startEpochSeconds,
            endEpochSeconds = r.lap.endEpochSeconds,
            lats = r.lap.lats,
            lons = r.lap.lons,
        )
    }

    val autoLap = if (!useSplits && !workout && !pool) uniformLapDistance(segments) else null
    val columns = when {
        pool -> LapColumns.Pool
        workout -> LapColumns.Workout
        sport == LapSport.WalkHike -> LapColumns.WalkHike
        sport == LapSport.Cycling -> LapColumns.Cycling
        useSplits || autoLap != null -> LapColumns.UniformPace
        else -> LapColumns.MixedPace
    }
    val workSegments = segments.filter { it.role.isWork }
    val firstWorkDistance = workSegments.firstOrNull()?.distanceMeters
    val repeat = if ((pool || workout) && firstWorkDistance != null && firstWorkDistance > 0.0 &&
        workSegments.all {
            abs((it.distanceMeters ?: 0.0) - firstWorkDistance) <=
                firstWorkDistance * UNIFORM_TOLERANCE
        }
    ) {
        firstWorkDistance
    } else {
        null
    }
    val elevationBackdrop =
        sport == LapSport.WalkHike || typeKey.orEmpty().lowercase().contains("trail")
    return LapsModel(
        sport = sport,
        kind = when {
            pool || workout -> LapCardKind.Intervals
            useSplits -> LapCardKind.Splits
            else -> LapCardKind.Laps
        },
        columns = columns,
        axis = axis,
        segments = segments,
        averageSpeed = averageSpeed,
        autoLapMeters = if (useSplits) units.metersPerDistanceUnit else autoLap,
        computed = useSplits,
        poolLengthMeters = fit.poolLengthMeters,
        hasPower = segments.any { (it.power ?: 0) > 0 },
        repeatMeters = repeat,
        elevation = if (elevationBackdrop) fit.elevation?.takeIf { it.isUsable } else null,
        units = units,
    )
}

private class RawSegment(
    val index: Int,
    val lap: ActivityLap,
    val role: SegmentRole,
    val distance: Double?,
    val seconds: Double?,
) {
    val speed: Double?
        get() {
            val d = distance ?: return null
            val t = seconds ?: return null
            return if (d > 0.0 && t > 0.0) d / t else null
        }
}

private fun rawSegment(
    lap: ActivityLap,
    pool: Boolean,
    workout: Boolean,
    poolLength: Double?,
): RawSegment {
    val index = lap.number - 1
    if (pool) {
        val active = lap.activeLengths
        val distance = lap.distanceMeters?.takeIf { it > 0.0 }
            ?: if (active.isNotEmpty() && poolLength != null) active.size * poolLength else null
        val rest =
            lap.intensity == 1 || (active.isEmpty() && lap.lengths.isNotEmpty()) || distance == null
        return RawSegment(
            index,
            lap,
            if (rest) SegmentRole.Rest else SegmentRole.Work,
            distance,
            lap.durationSeconds,
        )
    }
    val role = if (workout) roleOf(lap.intensity) else SegmentRole.Work
    return RawSegment(
        index,
        lap,
        role,
        lap.distanceMeters?.takeIf {
            it > 0.0
        },
        lap.durationSeconds?.takeIf {
            it >
                0.0
        },
    )
}

/**
 * The common distance (m) when every lap but the last has the same distance (auto lap), else null. Needs at
 * least 2 laps before the last one, so two manual laps of chance-equal length do not count.
 */
fun uniformLapDistance(segments: List<LapSegment>): Double? {
    if (segments.size < 3) return null
    val head = segments.dropLast(1).map { it.distanceMeters ?: return null }
    val first = head.first()
    if (first <= 0.0) return null
    return if (head.all { abs(it - first) <= first * UNIFORM_TOLERANCE }) first else null
}

/**
 * One bar of the lap chart. [weight] is its share of the width (lap distance, or time without a distance);
 * [delta] is how much faster than the average it was, in the axis unit (positive = up = faster), not clipped.
 * [restTick] = a pool rest, drawn as a tick on the zero line without width.
 */
data class LapBar(
    val segmentIndex: Int,
    val number: Int?,
    val weight: Double,
    val delta: Double?,
    val role: SegmentRole,
    val isStub: Boolean,
    val isFastest: Boolean,
    val restTick: Boolean,
)

/** The diverging bar chart: bars around the average [average] (axis unit), half-height [span]. */
data class LapChartModel(val bars: List<LapBar>, val average: Double, val span: Double) {
    /** Whether [bar] leaves the axis: a stub, or a step that is no work. */
    fun leavesAxis(bar: LapBar): Boolean =
        bar.delta != null && abs(bar.delta) > span + SPAN_TOLERANCE
}

/**
 * Chart of [model] (docs/ux-activity-extras.md 2.4): bars go up for faster than the average and down for slower;
 * the span is the largest |delta| of the full work laps rounded up to [LapAxis.spanStep] (at least one step).
 * Null without an average.
 */
fun lapChart(model: LapsModel): LapChartModel? {
    val average = model.averageValue ?: return null
    val axis = model.axis
    val bars = model.segments.map { s ->
        val value = axis.of(s.speed, model.units)
        val delta = value?.let { if (axis.lowerIsFaster) average - it else it - average }
        val rest = s.role == SegmentRole.Rest
        LapBar(
            segmentIndex = s.index,
            number = s.number,
            weight = if (rest &&
                model.columns == LapColumns.Pool
            ) {
                0.0
            } else {
                (s.distanceMeters ?: s.seconds ?: 0.0)
            },
            delta = delta,
            role = s.role,
            isStub = s.isStub,
            isFastest = s.isFastest,
            restTick = rest && model.columns == LapColumns.Pool,
        )
    }
    val largest =
        bars.filter { it.role.isWork && !it.isStub }.mapNotNull { it.delta?.let(::abs) }.maxOrNull()
            ?: 0.0
    val step = axis.spanStep
    val span = maxOf(step, ceil(largest / step - 1e-9) * step)
    return LapChartModel(bars, average, span)
}
