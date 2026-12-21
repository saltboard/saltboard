// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.HotSeason
import io.github.saltboard.core.metric.MetersPace
import io.github.saltboard.core.metric.ROWING_SPLIT_METERS
import io.github.saltboard.core.metric.isRowing
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.art.SceneClassifier
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.GarminProductNames
import io.github.saltboard.data.fit.GarminProducts
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.parseGarminLocalDateTime
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToLong

/*
 * Pure display logic of the activity detail screen (health.md 5, product.md 5). No Android or Compose
 * dependencies besides R ids, so everything here is unit-tested on the JVM.
 */

/**
 * "Session [index] of [total] that day": this activity among the same-type activities of its day.
 * Not the runs (waves) inside one activity: those come from the FIT file, see [RunsUi].
 */
data class SessionCount(val index: Int, val total: Int)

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

                LapSport.Rowing -> WholeNoun.Session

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

    /**
     * m/s -> a pace per [meters] ([MetersPace]): the swim pace `3:31` `/100 m`, the rowing split
     * `2:05` `/500 m` (meters in both unit systems). The value carries [meters], so TalkBack reads
     * it in words ([StatValue.perMeters]). Null for missing or non-positive speed.
     */
    fun pacePerMeters(mps: Double?, meters: Long): StatValue? = MetersPace.of(mps, meters)?.let {
        StatValue(minutesSeconds(it.seconds), Format.perMetersSymbol(meters), perMeters = meters)
    }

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
    val stats = withSplitTile(
        statsFor(kind, summary, openWater, elevationUnreliable, units),
        if (isRowing(activity.typeKey)) {
            ActivityFormat.pacePerMeters(movingSpeedOf(summary), ROWING_SPLIT_METERS)
        } else {
            null
        },
    )
    val lapsUi = buildLapsUi(
        buildLapsModel(activity.typeKey, runs, units),
        ScopeSeriesSource(details, runs),
        water,
        speed != null,
        utcOffsetSeconds(summary),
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
