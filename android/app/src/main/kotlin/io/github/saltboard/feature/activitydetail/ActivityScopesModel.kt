// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.HotSeason
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.art.Comparison
import io.github.saltboard.core.ui.art.ComparisonUnit
import io.github.saltboard.core.ui.art.SceneClassifier
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.map.TrackRun
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.GarminProductNames
import io.github.saltboard.data.fit.GarminProducts
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.parseGarminLocalDateTime
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.roundToLong

/** One row of the runs list. */
data class RunRow(
    val number: Int,
    val distance: StatValue?,
    val duration: String?,
    val avgSpeed: StatValue?,
    val maxSpeed: StatValue?,
    val isLongest: Boolean,
)

/** The "Runs" section: summary tiles, one row per run and the segments for the map. */
data class RunsUi(
    val summary: List<StatItem>,
    val rows: List<RunRow>,
    val mapRuns: List<TrackRun>,
    /** One entry per run, in run order: what the screen shows in that run's scope (ux-activity-extras.md §7). */
    val scopes: List<RunScope> = emptyList(),
    /** Each run's time range on the session HR/speed charts, in elapsed minutes (see [runChartBands]). */
    val chartBands: List<ClosedFloatingPointRange<Double>> = emptyList(),
) {
    val count: Int get() = rows.size
    fun scope(number: Int?): RunScope? = number?.let { n -> scopes.firstOrNull { it.number == n } }
}

/**
 * Everything scoped to one run: its stats grid (Distance, Duration, Avg/Max speed, Avg/Max HR, Calories as a
 * plain total), its HR/speed charts (x from 0 = run start) and its local start/end time.
 */
data class RunScope(
    val number: Int,
    val isLongest: Boolean,
    val stats: List<StatItem>,
    val heartRate: ChartSeries?,
    val speed: ChartSeries?,
    val hasGps: Boolean,
    val startLocal: LocalTime?,
    val endLocal: LocalTime?,
) {
    /**
     * The entry's wall-clock span for the scope stepper: `07:12–07:19`, `7:12–7:19 AM`, or just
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
 * What one scope entry is called: a wakesurf run, a lap, a computed km split or an interval.
 * [noGps] is the note shown when the selected entry has no track ("No GPS for this lap"), [mapOf]
 * the map's label ("Map of lap 3"), so a walk never talks about "runs".
 */
enum class ScopeNoun(@param:StringRes val noGps: Int, @param:StringRes val mapOf: Int) {
    Run(R.string.act_run_no_gps, R.string.act_map_of_run),
    Lap(R.string.act_lap_no_gps, R.string.act_map_of_lap),
    Split(R.string.act_split_no_gps, R.string.act_map_of_split),
    Interval(R.string.act_interval_no_gps, R.string.act_map_of_interval),
}

/** What the whole-activity scope is called: "Session" for wakesurf, "Whole run", "Whole ride", ... */
enum class WholeNoun { Session, Run, Walk, Hike, Ride, Swim, Activity }

/**
 * The scope bar's entries (ux-activity-extras.md §7, reused for laps in docs/ux-activity-extras.md 2.3): one [RunScope]
 * per selectable run or lap. [RunScope.isLongest] marks the starred entry (longest run, fastest lap).
 */
data class ScopeSet(val noun: ScopeNoun, val whole: WholeNoun, val entries: List<RunScope>) {
    val count: Int get() = entries.size
    fun scope(number: Int?): RunScope? = number?.let { n -> entries.firstOrNull { it.number == n } }
}

/**
 * The laps card and its scopes: [model] (segments, columns, chart), one [RunScope] per selectable segment and the
 * segments' tracks for the map (drawn only in lap scope).
 */
data class LapsUi(val model: LapsModel, val scopes: List<RunScope>, val mapRuns: List<TrackRun>)

/** A chart series: x in minutes since the start, y in the display unit. */
data class ChartSeries(val x: List<Double>, val y: List<Double>) {
    val average: Double get() = if (y.isEmpty()) 0.0 else y.average()
    val max: Double get() = y.maxOrNull() ?: 0.0
}

/** Runs section from the FIT runs; null when there are none. [sessionSeconds] = the activity's duration. */
fun buildRunsUi(
    runs: ActivityRuns?,
    sessionSeconds: Double?,
    details: ActivityDetails? = null,
    water: Boolean = true,
    utcOffsetSeconds: Long? = null,
    units: UnitSystem = UnitSystem.Metric,
): RunsUi? {
    if (runs == null || runs.count == 0) return null
    val f = ActivityFormat
    val longest = runs.longest?.number
    val summary = listOfNotNull(
        StatItem(R.string.act_stat_total_runs, StatValue(Format.integer(runs.count))),
        runs.longest?.distanceMeters?.let {
            StatItem(
                R.string.act_stat_longest_run,
                f.distance(it, units) ?: return@let null,
            )
        },
        f.speed(runs.maxSpeed, units)?.let { StatItem(R.string.act_stat_max_speed, it) },
        f.duration(runs.activeSeconds)?.let { StatItem(R.string.act_stat_active_time, it) },
        f.duration(sessionSeconds)?.let { StatItem(R.string.act_stat_session_time, it) },
    )
    val rows = runs.runs.map { run ->
        RunRow(
            number = run.number,
            distance = f.distance(run.distanceMeters, units),
            duration = run.durationSeconds?.takeIf { it > 0.0 }?.let(Format::clock),
            avgSpeed = f.speed(run.avgSpeed, units),
            maxSpeed = f.speed(run.maxSpeed, units),
            isLongest = run.number == longest,
        )
    }
    val mapRuns = runs.runs.map { run ->
        TrackRun(
            number = run.number,
            points = run.lats.zip(run.lons),
            highlight =
                run.number == longest,
        )
    }
    val series = ScopeSeriesSource(details, runs)
    val scopes = runs.runs.map { run ->
        val startMs = run.startEpochSeconds?.times(1000)
        val endMs = run.endEpochSeconds?.times(1000)
            ?: run.elapsedSeconds?.let { e -> startMs?.plus((e * 1000).toLong()) }
        val toLocal = { epoch: Long? ->
            if (epoch == null || utcOffsetSeconds == null) {
                null
            } else {
                LocalDateTime.ofEpochSecond(
                    epoch + utcOffsetSeconds,
                    0,
                    ZoneOffset.UTC,
                ).toLocalTime()
            }
        }
        RunScope(
            number = run.number,
            isLongest = run.number == longest,
            stats = runStats(run, water, units),
            heartRate = if (startMs != null && endMs != null) {
                series.window(
                    ActivityDetails.KEY_HEART_RATE,
                    startMs,
                    endMs,
                    scale = 1.0,
                    positiveOnly = true,
                )
            } else {
                null
            },
            speed = if (startMs != null && endMs != null) {
                series.window(
                    ActivityDetails.KEY_SPEED,
                    startMs,
                    endMs,
                    scale = units.speed(1.0),
                    positiveOnly = false,
                )
            } else {
                null
            },
            hasGps = run.lats.size >= 2,
            startLocal = toLocal(run.startEpochSeconds),
            endLocal = toLocal(
                run.endEpochSeconds
                    ?: run.startEpochSeconds?.let { st ->
                        run.elapsedSeconds?.let { st + it.toLong() }
                    },
            ),
        )
    }
    return RunsUi(summary, rows, mapRuns, scopes, runChartBands(runs, details))
}

/**
 * Time ranges of the runs on the session charts, whose x is elapsed minutes ([heartRateSeries], [speedSeries]).
 * A run's epoch window is mapped to elapsed time through the details rows that carry both a timestamp and the
 * elapsed duration: the last row at or before the instant, plus the wall-clock time since that row. Without
 * such rows (no details on Garmin, #225) the charts come from the FIT streams ([fitHeartRateSeries],
 * [fitSpeedSeries]), whose x is minutes since the streams' start, and the bands use the same.
 * Runs without a start or end are skipped; empty when neither the details nor the streams have a time base.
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

/** Stats grid of one run (ux-activity-extras.md §7): calories are the split total only (splits have no BMR). */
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
 * Laps card with one scope per selectable segment (docs/ux-activity-extras.md 2.3): its stats, its HR (and, when
 * the activity has a speed chart, speed) window from [series] (the details, else the FIT streams), its track and
 * local start/end time.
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
    val toLocal = { epoch: Long? ->
        if (epoch == null || utcOffsetSeconds == null) {
            null
        } else {
            LocalDateTime.ofEpochSecond(epoch + utcOffsetSeconds, 0, ZoneOffset.UTC).toLocalTime()
        }
    }
    val scopes = model.selectable.map { seg ->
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
                    startMs!!,
                    endMs!!,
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
                    startMs!!,
                    endMs!!,
                    units.speed(1.0),
                    false,
                )
            } else {
                null
            },
            hasGps = seg.lats.size >= 2,
            startLocal = toLocal(seg.startEpochSeconds),
            endLocal = toLocal(seg.endEpochSeconds),
        )
    }
    val mapRuns = model.selectable.map { seg ->
        TrackRun(number = seg.number!!, points = seg.lats.zip(seg.lons), highlight = seg.isFastest)
    }
    return LapsUi(model, scopes, mapRuns)
}

/**
 * Stats grid of one lap (docs/ux-activity-extras.md 2.3): Distance, Time, Pace (or Speed), Avg/Max HR, then
 * Elev. gain, Avg power or SWOLF, and the lap's calories as a plain total (laps have no BMR split).
 */
fun lapStats(
    seg: LapSegment,
    model: LapsModel,
    water: Boolean,
    units: UnitSystem = model.units,
): List<StatItem> {
    val f = ActivityFormat
    val swim = model.axis == LapAxis.PacePer100m
    return listOfNotNull(
        (if (swim) f.meters(seg.distanceMeters) else f.distance(seg.distanceMeters, units))?.let {
            StatItem(R.string.act_stat_distance, it)
        },
        f.duration(seg.seconds)?.let { StatItem(R.string.act_stat_duration, it) },
        when (model.axis) {
            LapAxis.Pace -> f.pace(seg.speed, units)?.let {
                StatItem(R.string.act_stat_avg_pace, it)
            }

            LapAxis.PacePer100m -> f.pacePer100m(seg.speed)?.let {
                StatItem(R.string.act_stat_avg_pace, it)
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
        seg.power?.let { StatItem(R.string.act_stat_power, StatValue(Format.integer(it), "W")) },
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
 * [yKey] of the details rows whose `directTimestamp` (epoch ms) lies in [startMs]..[endMs], against minutes since
 * [startMs]. Null when fewer than 2 points.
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

/** (epoch ms, value) [pairs] as a chart in minutes since [startMs], values times [scale]; null below 2 points. */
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
 * Where the heart-rate and speed windows of a run or lap scope come from: the details' rows, else the same
 * window of the FIT streams of [fit] (no details on Garmin, #225).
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
