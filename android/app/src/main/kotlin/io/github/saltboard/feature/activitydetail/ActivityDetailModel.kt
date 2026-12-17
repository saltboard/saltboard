// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
import io.github.saltboard.R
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
import io.github.saltboard.core.ui.theme.ActivityGroup
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.ActivityRun
import io.github.saltboard.data.fit.ActivityRuns
import io.github.saltboard.data.fit.ActivityStreams
import io.github.saltboard.data.fit.GarminProductNames
import io.github.saltboard.data.fit.GarminProducts
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.parseGarminLocalDateTime
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.roundToLong

/*
 * Pure display logic of the activity detail screen (health.md 5, product.md 5). No Android or Compose
 * dependencies besides R ids, so everything here is unit-tested on the JVM.
 */

/** A number and its unit symbol; the unit is rendered smaller (design.md 2.2). */
data class StatValue(val number: String, val unit: String = "")

/**
 * One tile of the stats grid. [dimmed] = shown greyed out with a caveat (wrist HR in water, unreliable elevation).
 * [comparison] = the playful comparison ("≈ 1½ palms", docs/ux-activity-extras.md 1.4), shown in the tile's info
 * sheet when the "Surf art" setting is on, never inside the tile (tiles keep one height).
 * [info] = what else the info sheet explains; a dimmed tile gets its caveat ([StatInfo.forDimmed]).
 */
data class StatItem(
    @param:StringRes val label: Int,
    val value: StatValue,
    val dimmed: Boolean = false,
    val comparison: Comparison? = null,
    val info: StatInfo? = StatInfo.forDimmed(label, dimmed),
) {
    /**
     * Whether the tile shows an ⓘ and opens its info sheet on tap (docs/ux-activity-extras.md 1.2.1: an ⓘ always
     * means "tap for details", a tile without one has nothing to explain): always for [info], for a [comparison]
     * only with Surf art on.
     */
    fun hasInfoSheet(surfArt: Boolean): Boolean = info != null || (surfArt && comparison != null)
}

/** What a stat tile's info sheet explains besides a comparison. */
enum class StatInfo {
    /** Garmin's sweat-loss estimate: "Garmin estimate" and how to read it (docs/ux-activity-extras.md 1.2). */
    SweatLoss,

    /** Wrist heart rate in water: why it is less accurate and what Avg / Max mean (health.md 5). */
    WaterHeartRate,

    /** The watch recorded invalid altitude, so the elevation gain is unreliable (section 2.1). */
    UnreliableElevation,
    ;

    companion object {
        /** The caveat of a [dimmed] tile: elevation gain or heart rate in water; none when not dimmed. */
        fun forDimmed(@StringRes label: Int, dimmed: Boolean): StatInfo? = when {
            !dimmed -> null
            label == R.string.act_stat_elevation_gain -> UnreliableElevation
            else -> WaterHeartRate
        }
    }
}

/**
 * Adds the sweat-loss tile ([ml] of Garmin's estimate, in [units]) to the session stats: right after the
 * Intensity tile when there is one (so it shares its row), else at the end. Missing or 0 adds nothing.
 */
fun withSweatLossTile(stats: List<StatItem>, ml: Double?, units: UnitSystem): List<StatItem> {
    if (ml == null || ml <= 0.0) return stats
    val volume = Format.volumeMeasure(ml, units)
    val tile = StatItem(
        R.string.act_sweat_loss,
        StatValue(volume.number, volume.unit.symbol),
        info = StatInfo.SweatLoss,
    )
    val at = stats.indexOfFirst { it.label == R.string.act_stat_intensity_minutes }
    return if (at < 0) stats + tile else stats.take(at + 1) + tile + stats.drop(at + 1)
}

/** The grid's rows: [columns] tiles per row in order, the last row padded by the screen. */
fun statRows(stats: List<StatItem>, columns: Int): List<List<StatItem>> =
    stats.chunked(columns.coerceAtLeast(1))

/** Which stats layout an activity gets. */
enum class DetailKind {
    Run,
    Walk,
    Swim,
    Wakesurf,
    WaterSport,
    Cycling,
    Generic,
    ;

    /** Wrist HR is unreliable in water (health.md 5). */
    val isWater: Boolean get() = this == Swim || this == Wakesurf || this == WaterSport

    companion object {
        fun of(typeKey: String?): DetailKind {
            val key = typeKey.orEmpty().lowercase()
            if ("swim" in key) return Swim
            if ("wake" in key || "surf" in key) return Wakesurf
            return when (ActivityGroup.fromTypeKey(key)) {
                ActivityGroup.Run -> Run
                ActivityGroup.Walk -> Walk
                ActivityGroup.Bike -> Cycling
                ActivityGroup.WaterSports -> WaterSport
                ActivityGroup.Swim -> Swim
                else -> Generic
            }
        }
    }
}

/**
 * "Session [index] of [total] that day": this activity among the same-type activities of its day.
 * Not the runs (waves) inside one activity: those come from the FIT file, see [RunsUi].
 */
data class SessionCount(val index: Int, val total: Int)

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

/**
 * Calories of an activity as displayed (ux-activity-extras.md §6): [total] = [active] + [resting], from Garmin's `calories`
 * and `bmrCalories`. Rounded so the parts always add up to the shown total: active = round(total) - round(resting).
 * [active]/[resting] are null when the split is not valid; the screen then shows a plain Calories tile.
 */
data class CaloriesBreakdown(val total: Long, val active: Long?, val resting: Long?) {
    val hasParts: Boolean get() = active != null && resting != null

    companion object {
        fun of(calories: Double?, bmrCalories: Double?): CaloriesBreakdown? {
            val total = calories?.takeIf { it > 0.0 } ?: return null
            val shownTotal = total.roundToLong()
            if (ActivityFormat.activeCalories(total, bmrCalories) ==
                null
            ) {
                return CaloriesBreakdown(shownTotal, null, null)
            }
            val resting = bmrCalories!!.roundToLong()
            val active = shownTotal - resting
            if (resting <= 0 || active <= 0) return CaloriesBreakdown(shownTotal, null, null)
            return CaloriesBreakdown(shownTotal, active, resting)
        }
    }
}

/**
 * The stats grid always ends with calories: a plain 1/3 "Calories" tile when there is no valid split
 * (the full-width breakdown tile is drawn by the screen otherwise). No tile without a total.
 */
fun withCaloriesTile(stats: List<StatItem>, calories: CaloriesBreakdown?): List<StatItem> =
    if (calories == null || calories.hasParts) {
        stats
    } else {
        stats +
            StatItem(
                R.string.act_stat_calories,
                StatValue(Format.integer(calories.total), Format.kcalSymbol()),
            )
    }

/** Everything the screen renders. */
data class ActivityDetailUi(
    val title: String?,
    val typeKey: String,
    val group: ActivityGroup,
    val kind: DetailKind,
    val start: LocalDateTime?,
    val location: String?,
    val stats: List<StatItem>,
    val track: List<GeoPoint>,
    val sessions: SessionCount?,
    val runs: RunsUi?,
    /** Valid total/active/resting split for the full-width Calories tile; null = plain tile in [stats] or none. */
    val calories: CaloriesBreakdown?,
    val heartRate: ChartSeries?,
    val speed: ChartSeries?,
    val waterHrCaveat: Boolean,
    val distanceApprox: Boolean,
    val hrNotRecorded: Boolean,
    val hotSeasonRun: Boolean,
    /** Recorded by a non-Garmin device or entered by hand: attributed to Garmin Connect, not a Garmin device. */
    val notFromGarminDevice: Boolean = false,
    /** Garmin model that recorded it (from the FIT file), e.g. "fenix 8"; null = plain "Garmin". */
    val deviceModel: String? = null,
    /** Garmin's sweat-loss estimate (ml, `waterEstimated`); null when missing or 0 (the tile is hidden). */
    val sweatMl: Double? = null,
    /** Laps, splits or intervals from the FIT file; null when the sport shows none or there are runs. */
    val laps: LapsUi? = null,
    /**
     * The elevation gain tile is shown but the watch recorded invalid altitude: the tile is dimmed,
     * has no palm comparison and an info note explains it ([ActivitySummary.elevationUnreliable],
     * [ActivityRuns.altitudeUnreliable]).
     */
    val elevationUnreliable: Boolean = false,
    /** Units of every value above (docs/ux-units.md); the screen's sweat tile uses them too. */
    val units: UnitSystem = UnitSystem.Metric,
    /** Where the scene art is set (docs/ux-art.md §7), worked out on the phone. */
    val sceneSetting: SceneSetting = SceneSetting.Tropical,
    /**
     * Pace/speed, elevation, heart-rate and cadence charts and the time in heart-rate zones from
     * the FIT file, per scope (docs/ux-activity-extras.md 5); null when there are none.
     */
    val charts: ScopedCharts? = null,
    /**
     * The summary has a start position, so the details should bring a GPS track: the map header
     * keeps its place while they load. Rarely wrong: a track without a start position adds the
     * header late, a start position without a track removes it.
     */
    val expectsTrack: Boolean = false,
    /** The summary has an average heart rate, so the details should bring the heart-rate series. */
    val expectsHeartRate: Boolean = false,
    /** A sport with a speed chart whose summary has an average speed. */
    val expectsSpeed: Boolean = false,
) {
    val hasTrack: Boolean get() = track.size >= 2

    /** The scope bar: runs win over laps; null with fewer than 2 entries. */
    val scopeSet: ScopeSet?
        get() {
            runs?.let { r ->
                return ScopeSet(ScopeNoun.Run, WholeNoun.Session, r.scopes).takeIf {
                    it.count >
                        1
                }
            }
            val l = laps ?: return null
            val noun = when (l.model.kind) {
                LapCardKind.Laps -> ScopeNoun.Lap
                LapCardKind.Splits -> ScopeNoun.Split
                LapCardKind.Intervals -> ScopeNoun.Interval
            }
            val whole = when (l.model.sport) {
                LapSport.Run, LapSport.Treadmill -> WholeNoun.Run

                LapSport.WalkHike -> if (typeKey.lowercase().contains(
                        "hik",
                    )
                ) {
                    WholeNoun.Hike
                } else {
                    WholeNoun.Walk
                }

                LapSport.Cycling -> WholeNoun.Ride

                LapSport.PoolSwim, LapSport.OpenWater -> WholeNoun.Swim

                LapSport.Other -> WholeNoun.Activity
            }
            return ScopeSet(noun, whole, l.scopes).takeIf { it.count > 1 }
        }
}

object ActivityFormat {
    /** Elevation Garmin reports for water activities instead of "no data" (health.md 5). */
    const val ELEVATION_SENTINEL = -500.0

    /** Seconds -> `m:ss` (or `h:mm:ss`), rounding to whole seconds first so 59.6 s never prints as `0:60`. */
    fun minutesSeconds(seconds: Double): String = Format.clock(seconds.roundToLong())

    /**
     * m/s -> pace per km or mile in [units], e.g. `5:32` `/km`, `8:55` `/mi`. Null for missing or
     * non-positive speed.
     */
    fun pace(mps: Double?, units: UnitSystem = UnitSystem.Metric): StatValue? =
        mps?.takeIf { it > 0.0 }?.let {
            StatValue(minutesSeconds(units.paceSeconds(it)), units.paceUnit.symbol)
        }

    /** m/s -> swim pace per 100 m, e.g. `3:31` `/100 m` (meters in both systems: the pool's). */
    fun pacePer100m(mps: Double?): StatValue? = mps?.takeIf {
        it > 0.0
    }?.let { StatValue(minutesSeconds(100.0 / it), Format.per100mSymbol()) }

    /** m/s -> km/h or mph with one decimal. */
    fun speed(mps: Double?, units: UnitSystem = UnitSystem.Metric): StatValue? =
        mps?.takeIf { it > 0.0 }?.let { Format.speedMeasure(it, units).stat() }

    /**
     * Meters -> `6.42 km` / `3.99 mi` (two decimals, none from 100 up), or `850 m` / `300 ft` below
     * [UnitSystem.shortDistanceBelowMeters].
     */
    fun distance(meters: Double?, units: UnitSystem = UnitSystem.Metric): StatValue? {
        val m = meters?.takeIf { it > 0.0 } ?: return null
        if (m < units.shortDistanceBelowMeters) return Format.elevationMeasure(m, units).stat()
        val value = units.distance(m)
        val digits = if (value >= 100) 0 else 2
        return StatValue(Format.decimal(value, digits), units.distanceUnit.symbol)
    }

    /** Elevation (m) -> whole `m` / `ft`. */
    fun elevation(meters: Double, units: UnitSystem = UnitSystem.Metric): StatValue =
        Format.elevationMeasure(meters, units).stat()

    /** A [Measure] as a stats tile value. */
    private fun Measure.stat(): StatValue = StatValue(number, unit.symbol)

    /** Meters, always in m (swims). */
    fun meters(meters: Double?): StatValue? =
        meters?.takeIf { it > 0.0 }?.let { Format.metersMeasure(it).stat() }

    fun duration(seconds: Double?): StatValue? = seconds?.takeIf {
        it > 0.0
    }?.let { StatValue(Format.clock(it)) }

    fun bpm(value: Double?): StatValue? = value?.takeIf {
        it > 0.0
    }?.let { StatValue(Format.integer(it), Format.bpmSymbol()) }

    /**
     * Active calories as Garmin Connect shows them: total minus the resting (BMR) part.
     * Null when a value is missing or invalid (resting <= 0, resting > total, active <= 0): then only the total is shown.
     */
    fun activeCalories(total: Double?, bmr: Double?): Double? =
        ActivityTotals.activeCalories(total, bmr)

    /** Moderate + 2 x vigorous (Garmin's definition, health.md 2). */
    fun intensityMinutes(moderate: Int?, vigorous: Int?): Int? {
        if (moderate == null && vigorous == null) return null
        return (moderate ?: 0) + 2 * (vigorous ?: 0)
    }
}

/**
 * Number of same-type activities that started on [day], and the position of [activityId] among them
 * in start order. Never less than 1 (the current activity counts even when the list does not contain it yet).
 */
fun sessionsOnDay(
    activities: List<ActivityListItem>,
    activityId: Long,
    typeKey: String,
    day: LocalDate,
): SessionCount {
    val sameDay = activities
        .filter { it.typeKey == typeKey && it.startLocalDateTime?.toLocalDate() == day }
        .distinctBy { it.activityId }
        .sortedWith(compareBy({ it.startLocalDateTime }, { it.activityId }))
    val position = sameDay.indexOfFirst { it.activityId == activityId }
    return if (position <
        0
    ) {
        SessionCount(index = sameDay.size + 1, total = sameDay.size + 1)
    } else {
        SessionCount(position + 1, sameDay.size)
    }
}

/** HR series (bpm) against elapsed minutes, or null if absent/too short. */
fun heartRateSeries(details: ActivityDetails?): ChartSeries? {
    val pairs = details?.xy(ActivityDetails.KEY_ELAPSED, ActivityDetails.KEY_HEART_RATE).orEmpty()
        .filter { it.second > 0.0 }
    if (pairs.size < 2) return null
    return ChartSeries(pairs.map { it.first / 60.0 }, pairs.map { it.second })
}

/** Speed series (km/h or mph, [units]) against elapsed minutes, or null if absent/too short. */
fun speedSeries(details: ActivityDetails?, units: UnitSystem = UnitSystem.Metric): ChartSeries? {
    val pairs = details?.xy(ActivityDetails.KEY_ELAPSED, ActivityDetails.KEY_SPEED).orEmpty()
        .filter { it.second >= 0.0 }
    if (pairs.size < 2 || pairs.none { it.second > 0.0 }) return null
    return ChartSeries(pairs.map { it.first / 60.0 }, pairs.map { units.speed(it.second) })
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
                windowSeries(
                    details,
                    ActivityDetails.KEY_HEART_RATE,
                    startMs,
                    endMs,
                    scale = 1.0,
                    positiveOnly = true,
                    streams = runs.streams,
                )
            } else {
                null
            },
            speed = if (startMs != null && endMs != null) {
                windowSeries(
                    details,
                    ActivityDetails.KEY_SPEED,
                    startMs,
                    endMs,
                    scale = units.speed(1.0),
                    positiveOnly = false,
                    streams = runs.streams,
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
 * the activity has a speed chart, speed) window from the details, else from the FIT [streams], its track and
 * local start/end time.
 */
fun buildLapsUi(
    model: LapsModel?,
    details: ActivityDetails?,
    water: Boolean,
    withSpeed: Boolean,
    utcOffsetSeconds: Long?,
    units: UnitSystem = model?.units ?: UnitSystem.Metric,
    streams: ActivityStreams? = null,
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
                windowSeries(
                    details,
                    ActivityDetails.KEY_HEART_RATE,
                    startMs!!,
                    endMs!!,
                    1.0,
                    true,
                    streams,
                )
            } else {
                null
            },
            speed = if (window &&
                withSpeed
            ) {
                windowSeries(
                    details,
                    ActivityDetails.KEY_SPEED,
                    startMs!!,
                    endMs!!,
                    units.speed(1.0),
                    false,
                    streams,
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
 * [startMs]. Without such rows (no details on Garmin, #225) the same window of the FIT [streams] stands in, for
 * heart rate and speed. Null when fewer than 2 points.
 */
fun windowSeries(
    details: ActivityDetails?,
    yKey: String,
    startMs: Long,
    endMs: Long,
    scale: Double,
    positiveOnly: Boolean,
    streams: ActivityStreams? = null,
): ChartSeries? {
    fun keep(ts: Double, y: Double) =
        ts >= startMs && ts <= endMs && (if (positiveOnly) y > 0.0 else y >= 0.0)
    val pairs = details?.xy(ActivityDetails.KEY_TIMESTAMP, yKey).orEmpty()
        .filter { (ts, y) -> keep(ts, y) }
        .sortedBy { it.first }
        .takeIf { it.size >= 2 }
        ?: streamPoints(streams, yKey).filter { (ts, y) -> keep(ts, y) }
    if (pairs.size < 2) return null
    return ChartSeries(
        pairs.map {
            (it.first - startMs) / 60_000.0
        },
        pairs.map { it.second * scale },
    )
}

/**
 * The FIT [streams] values of the details series [yKey] (heart rate or speed) against wall-clock epoch
 * milliseconds, in time order; empty for any other key or without streams.
 */
private fun streamPoints(streams: ActivityStreams?, yKey: String): List<Pair<Double, Double>> {
    val s = streams ?: return emptyList()
    val values: List<Double?> = when (yKey) {
        ActivityDetails.KEY_HEART_RATE -> s.heartRate.map { it?.toDouble() }
        ActivityDetails.KEY_SPEED -> s.speedMps
        else -> return emptyList()
    }
    return s.seconds.indices.mapNotNull { i ->
        val y = values.getOrNull(i) ?: return@mapNotNull null
        (s.startEpochSeconds + s.seconds[i]) * MILLIS_PER_SECOND to y
    }
}

private const val MILLIS_PER_SECOND = 1000.0

/** Offset of the activity's local time from UTC, from the summary's local and GMT start times. */
fun utcOffsetSeconds(summary: ActivitySummary): Long? {
    val local = summary.startLocalDateTime ?: return null
    val gmt = parseGarminLocalDateTime(summary.startTimeGMT) ?: return null
    return Duration.between(gmt, local).seconds
}

/**
 * Builds the screen model. [sessions] is only shown for wakesurf/wakeboard; [runs] comes from the FIT file
 * (runs and the recording device, whose model [productNames] names).
 */
fun buildActivityDetailUi(
    activity: Activity,
    details: ActivityDetails?,
    sessions: SessionCount?,
    runs: ActivityRuns? = null,
    units: UnitSystem = UnitSystem.Metric,
    productNames: GarminProductNames = GarminProducts,
): ActivityDetailUi {
    val summary = activity.summaryDTO ?: ActivitySummary()
    val kind = DetailKind.of(activity.typeKey)
    val water = kind.isWater
    val hr = heartRateSeries(details) ?: fitHeartRateSeries(runs?.streams)
    val hrRecorded = (summary.averageHR ?: 0.0) > 0.0 || hr != null
    val start = summary.startLocalDateTime
    val calories = CaloriesBreakdown.of(summary.calories, summary.bmrCalories)
    val notFromGarmin =
        activity.metadataDTO?.manufacturer?.let { !it.equals("GARMIN", ignoreCase = true) } ?: false
    val speedChart = kind == DetailKind.Wakesurf || kind == DetailKind.WaterSport ||
        kind == DetailKind.Cycling
    // Without the details' series, the FIT file's stand in (docs/ux-activity-extras.md 5.1).
    val speed = if (speedChart) {
        speedSeries(details, units) ?: fitSpeedSeries(runs?.streams, units)
    } else {
        null
    }
    val openWater = activity.typeKey.lowercase().contains("open_water")
    val elevationUnreliable = summary.elevationUnreliable || runs?.altitudeUnreliable == true
    val stats = statsFor(kind, summary, openWater, elevationUnreliable, units)
    val lapsUi = buildLapsUi(
        buildLapsModel(activity.typeKey, runs, units),
        details,
        water,
        speed != null,
        utcOffsetSeconds(summary),
        streams = runs?.streams,
    )
    // The details' polyline, else the FIT file's positions (#221).
    val track = ActivityRuns.trackOf(details, runs)
    return ActivityDetailUi(
        title = activity.activityName,
        typeKey = activity.typeKey,
        group = ActivityGroup.fromTypeKey(activity.typeKey),
        kind = kind,
        start = start,
        location = activity.locationName,
        stats = withSweatLossTile(
            withCaloriesTile(stats, calories),
            summary.waterEstimated,
            units,
        ),
        track = track,
        sessions = if (kind == DetailKind.Wakesurf) sessions else null,
        runs = buildRunsUi(
            runs,
            summary.duration,
            details,
            water,
            utcOffsetSeconds(summary),
            units,
        ),
        calories = calories?.takeIf { it.hasParts },
        heartRate = hr,
        speed = speed,
        waterHrCaveat = water && hrRecorded,
        distanceApprox = kind == DetailKind.Swim && (summary.distance ?: 0.0) > 0.0,
        hrNotRecorded = !hrRecorded,
        hotSeasonRun = kind == DetailKind.Run && start != null && start.month in HotSeason.MONTHS,
        // Unknown maker = plain "Garmin" (the brand guidelines' fallback); only a named other maker changes it.
        notFromGarminDevice = notFromGarmin,
        // Never attribute another maker's data to a Garmin model (brand guidelines).
        deviceModel = if (notFromGarmin) null else runs?.device?.modelName(productNames),
        sweatMl = summary.waterEstimated?.takeIf { it > 0.0 },
        units = units,
        laps = lapsUi,
        elevationUnreliable = elevationUnreliable &&
            stats.any { it.label == R.string.act_stat_elevation_gain },
        sceneSetting = activitySceneSetting(activity.typeKey, summary, track),
        charts = ActivityCharts.build(
            typeKey = activity.typeKey,
            streams = runs?.streams,
            zones = runs?.hrZones,
            laps = lapWindows(lapsUi?.model?.selectable.orEmpty()),
            units = units,
            elevationUnreliable = elevationUnreliable,
            bandLaps = lapWindows(lapsUi?.model?.segments.orEmpty()),
        ),
        expectsTrack = summary.startLatitude != null && summary.startLongitude != null,
        expectsHeartRate = (summary.averageHR ?: 0.0) > 0.0,
        expectsSpeed = speedChart && (summary.averageSpeed ?: 0.0) > 0.0,
    )
}

/**
 * Where the details (track and series) hold a place on screen, from what the summary promises
 * ([ActivityDetailUi.expectsTrack] and the charts) and where the details stand. Pure, so the screen
 * only draws it.
 *
 * @property mapPending the map header keeps its 40 % with a placeholder while the details load,
 *   or while the FIT file that can bring the track instead loads.
 * @property mapFailed the map header keeps its place with a failure icon; the details notice says
 *   why.
 * @property chartsPending the details are loading: the promised charts show placeholders
 *   ([pendingCharts]).
 */
data class DetailsLayout(
    val hasTrack: Boolean,
    val mapPending: Boolean,
    val mapFailed: Boolean,
    val chartsPending: Boolean,
) {
    /** The 40 % map header shows: the track, or its placeholder. */
    val hasHeader: Boolean get() = hasTrack || mapPending || mapFailed

    companion object {
        /**
         * The layout for [ui] while the details are [pending] (loading, nothing shown yet) or
         * [failed] (a details notice is shown). [trackPending] = the FIT file, whose positions
         * stand in for a track the details lack, is still loading: the map keeps its place
         * instead of leaving and coming back.
         */
        fun of(
            ui: ActivityDetailUi,
            pending: Boolean,
            failed: Boolean,
            trackPending: Boolean = false,
        ): DetailsLayout {
            val placeForMap = !ui.hasTrack && ui.expectsTrack
            return DetailsLayout(
                hasTrack = ui.hasTrack,
                mapPending = placeForMap && (pending || (trackPending && !failed)),
                mapFailed = placeForMap && failed,
                chartsPending = pending,
            )
        }
    }
}

/**
 * The placeholder of one details chart; [note] = the real card has a note line under its title
 * ([heartRateCardHasNote], [speedCardHasNote]), so the placeholder draws one too.
 */
data class ChartSlot(val note: Boolean)

/** The details charts that show placeholders in one scope; null = none for that chart. */
data class PendingCharts(val heartRate: ChartSlot?, val speed: ChartSlot?)

/**
 * The heart-rate card has a note line under its title: the water-sport caveat ([waterHrCaveat])
 * or the legend of shaded runs ([runBands]).
 */
fun heartRateCardHasNote(waterHrCaveat: Boolean, runBands: Boolean): Boolean =
    waterHrCaveat || runBands

/** The speed card has a note line under its title: the legend of shaded runs ([runBands]). */
fun speedCardHasNote(runBands: Boolean): Boolean = runBands

/**
 * The chart placeholders of one scope while the details load: a chart the summary promises
 * ([ActivityDetailUi.expectsHeartRate], [ActivityDetailUi.expectsSpeed]) that is not covered yet
 * ([heartRateCovered], [speedCovered]: shown, or replaced by a FIT chart). [runBands] = the scope
 * shades runs, which adds the legend line.
 */
fun DetailsLayout.pendingCharts(
    ui: ActivityDetailUi,
    heartRateCovered: Boolean,
    speedCovered: Boolean,
    runBands: Boolean,
): PendingCharts {
    if (!chartsPending) return PendingCharts(null, null)
    val heartRate = ui.expectsHeartRate && !heartRateCovered
    val speed = ui.expectsSpeed && !speedCovered
    return PendingCharts(
        heartRate = if (heartRate) {
            ChartSlot(heartRateCardHasNote(ui.waterHrCaveat, runBands))
        } else {
            null
        },
        speed = if (speed) ChartSlot(speedCardHasNote(runBands)) else null,
    )
}

/** The wall-clock windows of [segments] (numbered from 1 in order when not selectable). */
internal fun lapWindows(segments: List<LapSegment>): List<LapWindow> =
    segments.mapIndexedNotNull { i, seg ->
        val start = seg.startEpochSeconds ?: return@mapIndexedNotNull null
        val end = seg.endEpochSeconds ?: return@mapIndexedNotNull null
        LapWindow(seg.number ?: -(i + 1), start, end)
    }

/**
 * The local scene setting of an activity (docs/ux-art.md §7.2): its start point (or the
 * [track]'s first point), start date and lowest believable elevation, classified on the phone.
 */
internal fun activitySceneSetting(
    typeKey: String,
    summary: ActivitySummary,
    track: List<GeoPoint>,
): SceneSetting {
    val first = track.firstOrNull { it.lat != null && it.lon != null && it.valid != false }
    val lat = summary.startLatitude ?: first?.lat
    val lon = summary.startLongitude ?: first?.lon
    return SceneClassifier.classify(
        lat = lat,
        lon = if (lat == null) null else lon,
        date = summary.startLocalDateTime?.toLocalDate(),
        elevationM = summary.minElevation?.takeIf { !summary.elevationUnreliable },
        motif = SportMotif.fromTypeKey(typeKey),
    )
}

/**
 * Per-type stats grid (product.md 5, health.md 5). Missing values are dropped, never shown as "–". Elevation gain
 * of runs, walks, hikes and rides carries a palm comparison, the distance of an [openWater] swim a pool-length one
 * (docs/ux-activity-extras.md 1.4). With [elevationUnreliable] the gain is dimmed and gets no comparison:
 * it is Garmin's value, but built on invalid altitude.
 */
fun statsFor(
    kind: DetailKind,
    s: ActivitySummary,
    openWater: Boolean = false,
    elevationUnreliable: Boolean = false,
    units: UnitSystem = UnitSystem.Metric,
): List<StatItem> {
    val f = ActivityFormat
    val items = mutableListOf<StatItem>()
    fun add(
        @StringRes label: Int,
        value: StatValue?,
        dimmed: Boolean = false,
        comparison: Comparison? = null,
    ) {
        if (value != null) items += StatItem(label, value, dimmed, comparison)
    }
    val movingSpeed = s.averageMovingSpeed?.takeIf { it > 0.0 } ?: s.averageSpeed
    val water = kind.isWater
    val gainMeters = s.elevationGain?.takeIf {
        !water && it > 0.0 &&
            it != ActivityFormat.ELEVATION_SENTINEL
    }
    val elevationGain = gainMeters?.let { f.elevation(it, units) }
    val palms = if (!elevationUnreliable &&
        (kind == DetailKind.Run || kind == DetailKind.Walk || kind == DetailKind.Cycling)
    ) {
        Comparison.of(gainMeters, ComparisonUnit.Palm)
    } else {
        null
    }
    val intensity = f.intensityMinutes(s.moderateIntensityMinutes, s.vigorousIntensityMinutes)
        ?.takeIf { it > 0 }?.let { StatValue(Format.integer(it), Format.minutesSymbol()) }
    val steps = s.steps?.takeIf { it > 0 }?.let { StatValue(Format.integer(it)) }
    val trainingEffect = s.trainingEffect?.takeIf {
        it > 0.0
    }?.let { StatValue(Format.decimal(it)) }
    val power = s.averagePower?.takeIf { it > 0.0 }?.let { StatValue(Format.integer(it), "W") }

    when (kind) {
        DetailKind.Run -> {
            add(R.string.act_stat_distance, f.distance(s.distance, units))
            add(R.string.act_stat_duration, f.duration(s.duration))
            add(R.string.act_stat_avg_pace, f.pace(movingSpeed, units))
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR))
            add(R.string.act_stat_max_hr, f.bpm(s.maxHR))
            add(
                R.string.act_stat_cadence,
                s.averageRunCadence?.takeIf {
                    it > 0.0
                }?.let { StatValue(Format.integer(it), "spm") },
            )
            add(
                R.string.act_stat_stride,
                s.strideLength?.takeIf {
                    it > 0.0
                }?.let {
                    val stride = Format.shortLengthMeasure(it / 100.0, units)
                    StatValue(stride.number, stride.unit.symbol)
                },
            )
            add(
                R.string.act_stat_elevation_gain,
                elevationGain,
                dimmed = elevationUnreliable,
                comparison = palms,
            )
            add(R.string.act_stat_power, power)
            add(R.string.act_stat_training_effect, trainingEffect)
            add(R.string.act_stat_intensity_minutes, intensity)
        }

        DetailKind.Walk -> {
            add(R.string.act_stat_distance, f.distance(s.distance, units))
            add(R.string.act_stat_duration, f.duration(s.duration))
            add(R.string.act_stat_avg_pace, f.pace(movingSpeed, units))
            add(R.string.act_stat_steps, steps)
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR))
            add(
                R.string.act_stat_elevation_gain,
                elevationGain,
                dimmed = elevationUnreliable,
                comparison = palms,
            )
            add(R.string.act_stat_intensity_minutes, intensity)
        }

        DetailKind.Swim -> {
            add(
                R.string.act_stat_distance_approx,
                f.meters(s.distance),
                comparison = if (openWater) {
                    Comparison.of(
                        s.distance,
                        ComparisonUnit.PoolLength,
                    )
                } else {
                    null
                },
            )
            add(R.string.act_stat_duration, f.duration(s.duration))
            add(R.string.act_stat_avg_pace, f.pacePer100m(movingSpeed))
            add(
                R.string.act_stat_swolf,
                s.averageSWOLF?.takeIf {
                    it > 0.0
                }?.let { StatValue(Format.integer(it)) },
            )
            add(
                R.string.act_stat_strokes,
                s.totalNumberOfStrokes?.takeIf {
                    it > 0.0
                }?.let { StatValue(Format.integer(it)) },
            )
            add(
                R.string.act_stat_stroke_rate,
                s.averageSwimCadence?.takeIf {
                    it > 0.0
                }?.let { StatValue(Format.integer(it), "spm") },
            )
            add(
                R.string.act_stat_stroke_distance,
                s.averageStrokeDistance?.takeIf {
                    it > 0.0
                }?.let { StatValue(Format.decimal(it, 2), MeasureUnit.Meter.symbol) },
            )
            add(
                R.string.act_stat_water_temp,
                s.averageTemperature?.let {
                    val temperature = Format.temperatureMeasure(it, units)
                    StatValue(temperature.number, temperature.unit.symbol)
                },
            )
            add(R.string.act_stat_moving_time, f.duration(s.movingDuration))
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR), dimmed = true)
            add(R.string.act_stat_max_hr, f.bpm(s.maxHR), dimmed = true)
        }

        DetailKind.Wakesurf, DetailKind.WaterSport -> {
            add(R.string.act_stat_session_time, f.duration(s.duration))
            add(R.string.act_stat_max_speed, f.speed(s.maxSpeed, units))
            add(R.string.act_stat_avg_speed, f.speed(movingSpeed, units))
            add(R.string.act_stat_distance, f.distance(s.distance, units))
            add(R.string.act_stat_moving_time, f.duration(s.movingDuration))
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR), dimmed = true)
            add(R.string.act_stat_max_hr, f.bpm(s.maxHR), dimmed = true)
        }

        DetailKind.Cycling -> {
            add(R.string.act_stat_distance, f.distance(s.distance, units))
            add(R.string.act_stat_duration, f.duration(s.duration))
            add(R.string.act_stat_avg_speed, f.speed(movingSpeed, units))
            add(R.string.act_stat_max_speed, f.speed(s.maxSpeed, units))
            add(
                R.string.act_stat_elevation_gain,
                elevationGain,
                dimmed = elevationUnreliable,
                comparison = palms,
            )
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR))
            add(R.string.act_stat_max_hr, f.bpm(s.maxHR))
            add(R.string.act_stat_power, power)
            add(R.string.act_stat_intensity_minutes, intensity)
        }

        DetailKind.Generic -> {
            add(R.string.act_stat_duration, f.duration(s.duration))
            add(R.string.act_stat_avg_hr, f.bpm(s.averageHR))
            add(R.string.act_stat_max_hr, f.bpm(s.maxHR))
            add(R.string.act_stat_training_effect, trainingEffect)
            add(R.string.act_stat_steps, steps)
            add(R.string.act_stat_distance, f.distance(s.distance, units))
            add(R.string.act_stat_intensity_minutes, intensity)
        }
    }
    return items
}
