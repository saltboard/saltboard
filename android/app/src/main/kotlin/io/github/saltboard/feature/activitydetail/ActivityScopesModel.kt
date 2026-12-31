// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.WATT_SYMBOL
import io.github.saltboard.core.ui.map.TrackGeometry
import io.github.saltboard.core.ui.map.TrackRun
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

/** One row of the runs list. */
data class RunRow(
    val number: Int,
    val distance: StatValue?,
    val durationSeconds: Double?,
    val avgSpeed: StatValue?,
    val maxSpeed: StatValue?,
    val isLongest: Boolean,
)

/**
 * The waves of a water sport or the runs of a snow sport (both FIT "runs", [noun]): one row each
 * and the segments for the map.
 */
data class RunsUi(
    val rows: List<RunRow>,
    val mapRuns: List<TrackRun>,
    val noun: ScopeNoun = ScopeNoun.Wave,
    /** Their totals where the strong card has none: the longest run and the active time. */
    val totals: List<StatItem> = emptyList(),
    /**
     * One entry per run, in run order: what the screen shows in that run's scope
     * (ux-activity-extras.md §7).
     */
    val scopes: List<RunScope> = emptyList(),
    /**
     * Each run's time range on the session HR/speed charts, in elapsed minutes (see
     * [runChartBands]).
     */
    val chartBands: List<ClosedFloatingPointRange<Double>> = emptyList(),
) {
    val count: Int get() = rows.size
    val bands: RunBands get() = RunBands(chartBands, noun)
    fun scope(number: Int?): RunScope? = number?.let { n -> scopes.firstOrNull { it.number == n } }
}

/** The shaded parts of a session chart, in minutes, and what they are. */
data class RunBands(val ranges: List<ClosedFloatingPointRange<Double>>, val noun: ScopeNoun) {
    val isEmpty: Boolean get() = ranges.isEmpty()

    companion object {
        val None = RunBands(emptyList(), ScopeNoun.Wave)
    }
}

/**
 * Everything scoped to one run: its stats grid (Distance, Duration, Avg/Max speed, Avg/Max HR,
 * Calories as a plain total), its HR/speed charts (x from 0 = run start) and its local start/end
 * time.
 */
data class RunScope(
    val number: Int,
    val isLongest: Boolean,
    val stats: List<StatItem>,
    val heartRate: ChartSeries?,
    val speed: ChartSeries?,
    /** At least one valid GPS point lies in the entry's window: the map shows them (#274). */
    val hasGps: Boolean,
    val startLocal: LocalTime?,
    val endLocal: LocalTime?,
) {
    /**
     * The entry's wall-clock span on the strong card: `07:12–07:19`, `7:12–7:19 AM`, or just
     * the start when the end is unknown; null without a start. [is24Hour] is the user's time
     * format (`is24HourClock()`).
     */
    fun clockText(is24Hour: Boolean): String? {
        val start = startLocal ?: return null
        val end = endLocal ?: return Format.timeOfDay(start, is24Hour)
        return Format.timeWindow(start, end, is24Hour)
    }
}

/**
 * What one scope entry is called: a wave, the run of a snow sport, a lap, a computed km split or an
 * interval. [noGps] is the note shown when the selected entry has no track ("No GPS for this lap"),
 * [mapOf] the map's label ("Map of lap 3") and [noRoute] its label when the entry has no GPS point,
 * so the map draws no route for it ("No route on the map for lap 3"); a walk never talks about
 * "runs".
 */
enum class ScopeNoun(
    @param:StringRes val noGps: Int,
    @param:StringRes val mapOf: Int,
    @param:StringRes val noRoute: Int,
) {
    Wave(R.string.act_wave_no_gps, R.string.act_map_of_wave, R.string.act_map_no_route_wave),
    Run(R.string.act_run_no_gps, R.string.act_map_of_run, R.string.act_map_no_route_run),
    Lap(R.string.act_lap_no_gps, R.string.act_map_of_lap, R.string.act_map_no_route_lap),
    Split(R.string.act_split_no_gps, R.string.act_map_of_split, R.string.act_map_no_route_split),
    Interval(
        R.string.act_interval_no_gps,
        R.string.act_map_of_interval,
        R.string.act_map_no_route_interval,
    ),
}

/** The map's TalkBack label for the selected [scope]; the whole activity's is [WholeNoun.mapOf]. */
@StringRes
fun ScopeNoun.mapLabel(scope: RunScope): Int = if (scope.hasGps) mapOf else noRoute

/**
 * What the whole-activity scope is called: "Session" for wakesurf, "Whole run", "Whole ride", ...
 * [mapOf] is the map's TalkBack label while nothing is selected ("Map of the whole walk").
 */
enum class WholeNoun(@param:StringRes val mapOf: Int) {
    Session(R.string.act_map_of_whole_session),
    Run(R.string.act_map_of_whole_run),
    Walk(R.string.act_map_of_whole_walk),
    Hike(R.string.act_map_of_whole_hike),
    Ride(R.string.act_map_of_whole_ride),
    Swim(R.string.act_map_of_whole_swim),
    Activity(R.string.act_map_of_whole_activity),
    ;

    companion object {
        /** The noun of an activity of Garmin type [typeKey], by its [LapSport]. */
        fun of(typeKey: String): WholeNoun = when (LapSport.of(typeKey)) {
            LapSport.Run, LapSport.Treadmill -> Run
            LapSport.WalkHike -> if ("hik" in typeKey.lowercase()) Hike else Walk
            LapSport.Cycling -> Ride
            LapSport.PoolSwim, LapSport.OpenWater -> Swim
            LapSport.Rowing -> Session
            LapSport.Other -> Activity
        }
    }
}

/**
 * The scope bar's entries (ux-activity-extras.md §7, reused for laps in docs/ux-activity-extras.md
 * 2.3): one [RunScope] per selectable run or lap. [RunScope.isLongest] marks the starred entry
 * (longest run, fastest lap).
 */
data class ScopeSet(val noun: ScopeNoun, val whole: WholeNoun, val entries: List<RunScope>) {
    val count: Int get() = entries.size
    fun scope(number: Int?): RunScope? = number?.let { n -> entries.firstOrNull { it.number == n } }
}

/**
 * The laps card and its scopes: [model] (segments, columns, chart), one [RunScope] per selectable
 * segment and the segments' tracks for the map (drawn only in lap scope).
 */
data class LapsUi(val model: LapsModel, val scopes: List<RunScope>, val mapRuns: List<TrackRun>)

/** A chart series: x in minutes since the start, y in the display unit. */
data class ChartSeries(val x: List<Double>, val y: List<Double>) {
    val average: Double get() = if (y.isEmpty()) 0.0 else y.average()
    val max: Double get() = y.maxOrNull() ?: 0.0

    /**
     * Points further apart than this break the line: a minute, or more where Garmin thins out a
     * recording of many hours to points that far apart.
     */
    val gapMinutes: Double
        get() = if (x.size < 2) 1.0 else maxOf(1.0, 3 * (x.last() - x.first()) / (x.size - 1))
}

/**
 * The waves, or the runs of a sport without [water], from the FIT file; null when there are none.
 */
fun buildRunsUi(
    runs: ActivityRuns?,
    details: ActivityDetails? = null,
    water: Boolean = true,
    utcOffsetSeconds: Long? = null,
    units: UnitSystem = UnitSystem.Metric,
): RunsUi? {
    if (runs == null || runs.count == 0) return null
    val f = ActivityFormat
    val distances = runs.runs.map { f.distance(it.distanceMeters, units) }
    // Waves that all read the same, or a single one, have no longest.
    val longest = runs.longest?.number.takeIf { distances.filterNotNull().distinct().size > 1 }
    val rows = runs.runs.zip(distances) { run, distance ->
        RunRow(
            number = run.number,
            distance = distance,
            durationSeconds = run.durationSeconds?.takeIf { it > 0.0 },
            avgSpeed = f.speed(run.avgSpeed, units),
            maxSpeed = f.speed(run.maxSpeed, units),
            isLongest = run.number == longest,
        )
    }
    val mapRuns = runs.runs.map { run ->
        TrackRun(
            number = run.number,
            points = TrackGeometry.validPoints(run.lats, run.lons),
            highlight =
                run.number == longest,
        )
    }
    val series = ScopeSeriesSource(details, runs)
    val scopes = runs.runs.map { run ->
        runScope(run, runStats(run, water, units), series, utcOffsetSeconds, units)
            .copy(isLongest = run.number == longest)
    }
    return RunsUi(
        rows = rows,
        mapRuns = mapRuns,
        noun = if (water) ScopeNoun.Wave else ScopeNoun.Run,
        totals = if (water) emptyList() else runTotals(runs, units),
        scopes = scopes,
        chartBands = runChartBands(runs, details),
    )
}

/**
 * What the strong card says of waves, for the runs of a snow sport: it leads with other numbers.
 */
private fun runTotals(runs: ActivityRuns, units: UnitSystem): List<StatItem> = listOfNotNull(
    ActivityFormat.distance(runs.longest?.distanceMeters, units)
        ?.let { StatItem(R.string.act_stat_longest_run, it) },
    ActivityFormat.duration(runs.activeSeconds)
        ?.let { StatItem(R.string.act_stat_active_time, it) },
)

/**
 * What the screen shows while the wave [run] is chosen: its numbers, its part of the charts, its
 * time.
 */
private fun runScope(
    run: ActivityRun,
    stats: List<StatItem>,
    series: ScopeSeriesSource,
    utcOffsetSeconds: Long?,
    units: UnitSystem,
): RunScope {
    val startMs = run.startEpochSeconds?.times(1000)
    val endMs = run.endEpochSeconds?.times(1000)
        ?: run.elapsedSeconds?.let { e -> startMs?.plus((e * 1000).toLong()) }
    fun window(yKey: String, scale: Double, positiveOnly: Boolean): ChartSeries? {
        if (startMs == null || endMs == null) return null
        return series.window(yKey, startMs, endMs, scale, positiveOnly)
    }
    return RunScope(
        number = run.number,
        isLongest = false,
        stats = stats,
        heartRate = window(ActivityDetails.KEY_HEART_RATE, scale = 1.0, positiveOnly = true),
        speed = window(ActivityDetails.KEY_SPEED, units.speed(1.0), positiveOnly = false),
        hasGps = TrackGeometry.validPoints(run.lats, run.lons).isNotEmpty(),
        startLocal = localTime(run.startEpochSeconds, utcOffsetSeconds),
        endLocal = localTime(endMs?.div(1000), utcOffsetSeconds),
    )
}

/** [epochSeconds] on the clock of the place; null while either is not known. */
private fun localTime(epochSeconds: Long?, utcOffsetSeconds: Long?): LocalTime? {
    if (epochSeconds == null || utcOffsetSeconds == null) return null
    return LocalDateTime.ofEpochSecond(epochSeconds + utcOffsetSeconds, 0, ZoneOffset.UTC)
        .toLocalTime()
}

/**
 * Time ranges of the runs on the session charts, whose x is elapsed minutes ([heartRateSeries],
 * [speedSeries]). A run's epoch window is mapped to elapsed time through the details rows that
 * carry both a timestamp and the elapsed duration: the last row at or before the instant, plus the
 * wall-clock time since that row. Without such rows (no details on Garmin, #225) the charts come
 * from the FIT streams ([fitHeartRateSeries], [fitSpeedSeries]), whose x is minutes since the
 * streams' start, and the bands use the same. Runs without a start or end are skipped; empty when
 * neither the details nor the streams have a time base.
 */
fun runChartBands(
    runs: ActivityRuns?,
    details: ActivityDetails?,
): List<ClosedFloatingPointRange<Double>> {
    val list = runs?.runs.orEmpty()
    if (list.isEmpty()) return emptyList()
    val anchors = details?.xy(ActivityDetails.KEY_TIMESTAMP, ActivityDetails.KEY_ELAPSED).orEmpty()
        .sortedBy { it.first }
    val streamsStart = runs?.streams?.takeIf { it.size >= 2 }?.startEpochSeconds
    if (anchors.isEmpty() && streamsStart == null) return emptyList()
    fun elapsedMinutes(epochMs: Double): Double {
        if (streamsStart != null && anchors.isEmpty()) {
            return ((epochMs / 1000.0 - streamsStart) / 60.0).coerceAtLeast(0.0)
        }
        val index = anchors.indexOfLast { it.first <= epochMs }.coerceAtLeast(0)
        val (ts, elapsed) = anchors[index]
        return ((elapsed + (epochMs - ts) / 1000.0) / 60.0).coerceAtLeast(0.0)
    }
    return list.mapNotNull { run ->
        val start = run.startEpochSeconds ?: return@mapNotNull null
        val end = run.endEpochSeconds?.toDouble()
            ?: run.elapsedSeconds?.let { start + it }
            ?: return@mapNotNull null
        val from = elapsedMinutes(start * 1000.0)
        val to = elapsedMinutes(end * 1000.0)
        if (to > from) from..to else null
    }
}

/**
 * Stats grid of one run (ux-activity-extras.md §7): calories are the split total only (splits have
 * no BMR).
 */
fun runStats(
    run: ActivityRun,
    water: Boolean,
    units: UnitSystem = UnitSystem.Metric,
): List<StatItem> {
    val f = ActivityFormat
    return listOfNotNull(
        f.distance(run.distanceMeters, units)?.let { StatItem(R.string.act_stat_distance, it) },
        f.duration(run.durationSeconds)?.let { StatItem(R.string.act_stat_duration, it) },
        f.speed(run.avgSpeed, units)?.let { StatItem(R.string.act_stat_avg_speed, it) },
        f.speed(run.maxSpeed, units)?.let { StatItem(R.string.act_stat_max_speed, it) },
        f.bpm(run.avgHr)?.let { StatItem(R.string.act_stat_avg_hr, it, dimmed = water) },
        f.bpm(run.maxHr?.toDouble())?.let {
            StatItem(R.string.act_stat_max_hr, it, dimmed = water)
        },
        run.calories?.takeIf {
            it > 0
        }?.let {
            StatItem(R.string.act_stat_calories, StatValue(Format.integer(it), Format.kcalSymbol()))
        },
    )
}

/**
 * Laps card with one scope per selectable segment (docs/ux-activity-extras.md 2.3): its stats, its
 * HR (and, when the activity has a speed chart, speed) window from [series] (the details, else the
 * FIT streams), its track and local start/end time.
 */
fun buildLapsUi(
    model: LapsModel?,
    series: ScopeSeriesSource,
    water: Boolean,
    withSpeed: Boolean,
    utcOffsetSeconds: Long?,
    units: UnitSystem = model?.units ?: UnitSystem.Metric,
): LapsUi? {
    if (model == null) return null
    // A lap's points are the FIT records inside its start..end window (FitLaps), so a lap with any
    // fix, indoor drift included, has GPS, and one without has none (#274).
    val mapRuns = model.selectable.map { seg ->
        TrackRun(
            number = seg.number!!,
            points = TrackGeometry.validPoints(seg.lats, seg.lons),
            highlight = seg.isFastest,
        )
    }
    val scopes = model.selectable.zip(mapRuns) { seg, mapRun ->
        val startMs = seg.startEpochSeconds?.times(1000)
        val endMs = seg.endEpochSeconds?.times(1000)
        val window = startMs != null && endMs != null
        RunScope(
            number = seg.number!!,
            isLongest = seg.isFastest,
            stats = lapStats(seg, model, water, units),
            heartRate = if (window) {
                series.window(
                    ActivityDetails.KEY_HEART_RATE,
                    startMs,
                    endMs,
                    1.0,
                    true,
                )
            } else {
                null
            },
            speed = if (window &&
                withSpeed
            ) {
                series.window(
                    ActivityDetails.KEY_SPEED,
                    startMs,
                    endMs,
                    units.speed(1.0),
                    false,
                )
            } else {
                null
            },
            hasGps = mapRun.points.isNotEmpty(),
            startLocal = localTime(seg.startEpochSeconds, utcOffsetSeconds),
            endLocal = localTime(seg.endEpochSeconds, utcOffsetSeconds),
        )
    }
    return LapsUi(model, scopes, mapRuns)
}

/**
 * How far a lap went, as the whole activity says it: a swim in its own unit ([swimDistance]),
 * rowing in meters, everything else in the user's units. Null without a distance.
 */
internal fun LapsModel.lapLength(meters: Double?): StatValue? = when (sport) {
    LapSport.PoolSwim, LapSport.OpenWater ->
        ActivityFormat.swim(meters, swimUnit, openWater = sport == LapSport.OpenWater)

    LapSport.Rowing -> ActivityFormat.length(meters, LengthUnit.Meters)

    else -> ActivityFormat.distance(meters, units)
}

/** The unit of a swim, by the pace of its laps. */
private val LapsModel.swimUnit: LengthUnit get() = axis.per?.unit ?: LengthUnit.Meters

/**
 * Stats grid of one lap (docs/ux-activity-extras.md 2.3): Distance, Time, Pace (or Speed), Avg/Max
 * HR, then Elev. gain, Avg power or SWOLF, and the lap's calories as a plain total (laps have no
 * BMR split).
 */
fun lapStats(
    seg: LapSegment,
    model: LapsModel,
    water: Boolean,
    units: UnitSystem = model.units,
): List<StatItem> {
    val f = ActivityFormat
    val swim = model.sport == LapSport.PoolSwim || model.sport == LapSport.OpenWater
    return listOfNotNull(
        model.lapLength(seg.distanceMeters)?.let { StatItem(R.string.act_stat_distance, it) },
        f.duration(seg.seconds)?.let { StatItem(R.string.act_stat_duration, it) },
        when (model.axis) {
            LapAxis.Pace -> f.pace(seg.speed, units)?.let {
                StatItem(R.string.act_stat_avg_pace, it)
            }

            LapAxis.PacePer100m, LapAxis.PacePer100yd -> model.axis.per?.let { length ->
                f.pacePerLength(seg.speed, length)?.let {
                    StatItem(R.string.act_stat_avg_pace, it)
                }
            }

            LapAxis.PacePer500m -> model.axis.per?.let { length ->
                f.pacePerLength(seg.speed, length)?.let {
                    StatItem(R.string.act_stat_avg_split, it)
                }
            }

            LapAxis.Speed -> f.speed(seg.speed, units)?.let {
                StatItem(R.string.act_stat_avg_speed, it)
            }
        },
        f.bpm(seg.avgHr?.toDouble())?.let {
            StatItem(R.string.act_stat_avg_hr, it, dimmed = water)
        },
        f.bpm(seg.maxHr?.toDouble())?.let {
            StatItem(R.string.act_stat_max_hr, it, dimmed = water)
        },
        seg.ascent?.takeIf { !swim && model.sport != LapSport.Treadmill }
            ?.let {
                StatItem(R.string.act_stat_elevation_gain, f.elevation(it.toDouble(), units))
            },
        seg.power?.let {
            StatItem(R.string.act_stat_power, StatValue(Format.integer(it), WATT_SYMBOL))
        },
        seg.swolf?.let { StatItem(R.string.act_stat_swolf, StatValue(Format.integer(it))) },
        seg.calories?.let {
            StatItem(
                R.string.act_stat_lap_calories,
                StatValue(Format.integer(it), Format.kcalSymbol()),
            )
        },
    )
}

/**
 * [yKey] of the details rows whose `directTimestamp` (epoch ms) lies in [startMs]..[endMs], against
 * minutes since [startMs]. Null when fewer than 2 points.
 */
fun windowSeries(
    details: ActivityDetails?,
    yKey: String,
    startMs: Long,
    endMs: Long,
    scale: Double,
    positiveOnly: Boolean,
): ChartSeries? {
    val pairs = details?.xy(ActivityDetails.KEY_TIMESTAMP, yKey).orEmpty()
        .filter { (ts, y) -> inWindow(ts, y, startMs, endMs, positiveOnly) }
        .sortedBy { it.first }
    return windowChart(pairs, startMs, scale)
}

/** True when the point ([epochMs], [y]) lies in [startMs]..[endMs] and counts as a reading. */
internal fun inWindow(
    epochMs: Double,
    y: Double,
    startMs: Long,
    endMs: Long,
    positiveOnly: Boolean,
) = epochMs >= startMs && epochMs <= endMs && (if (positiveOnly) y > 0.0 else y >= 0.0)

/**
 * (epoch ms, value) [pairs] as a chart in minutes since [startMs], values times [scale]; null below
 * 2 points.
 */
internal fun windowChart(
    pairs: List<Pair<Double, Double>>,
    startMs: Long,
    scale: Double,
): ChartSeries? {
    if (pairs.size < 2) return null
    return ChartSeries(
        pairs.map {
            (it.first - startMs) / 60_000.0
        },
        pairs.map { it.second * scale },
    )
}

/**
 * Where the heart-rate and speed windows of a run or lap scope come from: the details' rows, else
 * the same window of the FIT streams of [fit] (no details on Garmin, #225).
 */
class ScopeSeriesSource(private val details: ActivityDetails?, private val fit: ActivityRuns?) {
    /** [windowSeries] of the details, else [fitWindowSeries]; null when neither has 2 points. */
    fun window(
        yKey: String,
        startMs: Long,
        endMs: Long,
        scale: Double,
        positiveOnly: Boolean,
    ): ChartSeries? = windowSeries(details, yKey, startMs, endMs, scale, positiveOnly)
        ?: fitWindowSeries(fit?.streams, yKey, startMs..endMs, scale, positiveOnly)
}

/** The wall-clock windows of [segments] (numbered from 1 in order when not selectable). */
internal fun lapWindows(segments: List<LapSegment>): List<LapWindow> =
    segments.mapIndexedNotNull { i, seg ->
        val start = seg.startEpochSeconds ?: return@mapIndexedNotNull null
        val end = seg.endEpochSeconds ?: return@mapIndexedNotNull null
        LapWindow(seg.number ?: -(i + 1), start, end)
    }
