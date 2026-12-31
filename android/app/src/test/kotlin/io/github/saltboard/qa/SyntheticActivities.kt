// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * One made-up activity of a [SyntheticAccount]. Its heart rate, calories, climb and intensity
 * minutes follow from the sport's [SportRanges] and the time in motion, or from its FIT file. No
 * start position and no details with GPS: the map draws the made-up track of its synthetic FIT file
 * ([fitFixture], by default its sport's [SyntheticActivityKind.fitFixture]), where that file has
 * one.
 */
data class SyntheticActivity(
    val id: Long,
    val type: SyntheticActivityKind,
    val start: LocalDateTime,
    val durationSeconds: Double,
    val distanceMeters: Double?,
    val fitFixture: String = type.fitFixture,
    val name: String? = type.nameAt(start),
    /** False: started and stopped without a duration, a speed or a heart rate. */
    val measured: Boolean = true,
    /** False: recorded without a sensor for it. */
    val heartRate: Boolean = true,
    /** How hard it is, 0 to 1: the place inside the sport's ranges. */
    val effort: Double = 0.5,
    /** The file whose totals the activity has, if it is as long as its file. */
    val file: FileTotals? = null,
    /** The heart rate in its file, if its page opens that file. */
    val fileHeartRate: FileHeartRate? = null,
    /** Factor of the intensity minutes ([SyntheticChanges.intensity]). */
    val intensity: Double = 1.0,
) {
    private val movingMinutes = durationSeconds * MOVING_SHARE / 60

    val kcal: Double =
        movingMinutes / 60 * (file?.kcalPerHour ?: type.ranges.kcalPerHour.at(effort))
    val averageHr: Int = fileHeartRate?.average ?: type.ranges.heartRate.at(effort).roundToInt()
    val maxHr: Int = fileHeartRate?.highest ?: (averageHr + MAX_HR_RISE)
    val moderateMinutes: Int = minutesOf(type.ranges.moderate)
    val vigorousMinutes: Int = minutesOf(type.ranges.vigorous)

    /** Meters up; null for a sport without a climb. */
    val climbMeters: Double? = distanceMeters?.let { meters ->
        val perKm = file?.climbPerKm ?: type.ranges.climbPerKm?.at(effort)
        perKm?.let { it * meters / 1_000 }
    }

    /** Meters on foot, and the steps they take: 0 for a sport that is not on foot. */
    val footMeters: Double = distanceMeters?.takeIf { type.ranges.stepMeters != null } ?: 0.0
    val steps: Double = type.ranges.stepMeters?.let { footMeters / it } ?: 0.0

    private fun minutesOf(share: Double) = (movingMinutes * share * intensity).roundToInt()

    /** The activity as Garmin's activity list answers it, started in [zone]. */
    fun listItem(zone: ZoneId): ActivityListItem =
        if (measured) measuredItem(zone) else measuredItem(zone).bare()

    private fun measuredItem(zone: ZoneId): ActivityListItem = ActivityListItem(
        activityId = id,
        activityName = name,
        activityType = ActivityType(type.typeKey, type.typeId, type.parentTypeId),
        startTimeLocal = start.format(GARMIN_LOCAL),
        startTimeGMT = start.atZone(zone).withZoneSameInstant(ZoneOffset.UTC).format(GARMIN_LOCAL),
        beginTimestamp = start.atZone(zone).toInstant().toEpochMilli(),
        duration = durationSeconds,
        elapsedDuration = durationSeconds + 120,
        movingDuration = if (distanceMeters == null) 0.0 else durationSeconds * MOVING_SHARE,
        distance = distanceMeters,
        calories = kcal,
        averageHR = averageHr.toDouble().takeIf { heartRate },
        maxHR = maxHr.toDouble().takeIf { heartRate },
        averageSpeed = distanceMeters?.let { it / durationSeconds },
        maxSpeed = distanceMeters?.let {
            file?.maxSpeed ?: maxOf(1.6 * it / durationSeconds, type.boatSpeed)
        },
        elevationGain = climbMeters,
        moderateIntensityMinutes = moderateMinutes,
        vigorousIntensityMinutes = vigorousMinutes,
    )

    private fun ActivityListItem.bare() = ActivityListItem(
        activityId = activityId,
        activityName = activityName,
        activityType = activityType,
        startTimeLocal = startTimeLocal,
        startTimeGMT = startTimeGMT,
        beginTimestamp = beginTimestamp,
    )

    /** The activity as Garmin's activity details answer it, started in [zone]. */
    fun model(zone: ZoneId): Activity = with(listItem(zone)) {
        Activity(
            activityId = activityId,
            activityName = activityName,
            activityTypeDTO = activityType,
            summaryDTO = ActivitySummary(
                startTimeLocal = startTimeLocal,
                startTimeGMT = startTimeGMT,
                distance = distance,
                duration = duration,
                movingDuration = movingDuration,
                elapsedDuration = elapsedDuration,
                elevationGain = elevationGain,
                averageSpeed = averageSpeed,
                maxSpeed = maxSpeed,
                calories = calories,
                averageHR = averageHR,
                maxHR = maxHR,
                trainingEffect = 3.1.takeIf { measured },
                moderateIntensityMinutes = moderateIntensityMinutes,
                vigorousIntensityMinutes = vigorousIntensityMinutes,
                averageStrokeDistance = type.strokeMeters,
            ),
        )
    }

    companion object {
        /**
         * The part of the time in motion, the rest are stops: the pace of the moving time then
         * differs visibly from that of the whole duration.
         */
        const val MOVING_SHARE = 0.9

        /** The highest heart rate of an activity over its average, bpm. */
        private const val MAX_HR_RISE = 16

        private val GARMIN_LOCAL: DateTimeFormatter = DateTimeFormatter.ofPattern(
            "yyyy-MM-dd HH:mm:ss",
        )
    }
}

/** The sports of the data sets, each with a synthetic FIT file of the test fixtures. */
enum class SyntheticActivityKind(
    val typeKey: String,
    val typeId: Int,
    /** The name; `%s` stands for the part of the day it starts in. */
    private val title: String,
    val fitFixture: String,
    val parentTypeId: Int? = null,
    /** Meters per stroke, for swims. */
    val strokeMeters: Double? = null,
    /** The top speed (m/s) between the waves, on the boat, above that of every wave of its file. */
    val boatSpeed: Double = 0.0,
) {
    Running("running", 1, "%s run", "fit_run_5k_synthetic.zip"),
    Walking("walking", 9, "%s walk", "fit_walk_laps_synthetic.zip"),
    Wakesurfing(
        "wakesurfing",
        244,
        "Wakesurf",
        "fit_wakesurf_synthetic.zip",
        parentTypeId = 228,
        boatSpeed = 8.6,
    ),
    LapSwimming(
        "lap_swimming",
        27,
        "Pool swim",
        "fit_pool_1500_synthetic.zip",
        strokeMeters = 1.85,
    ),
    Strength("strength_training", 13, "Strength", "fit_workout_synthetic.zip"),
    Hiking("hiking", 3, "Hike", "fit_hike_synthetic.zip"),

    /** A rowing machine session: indoor, without GPS, with 500 m laps in its FIT file. */
    IndoorRowing("indoor_rowing", 160, "Indoor rowing", "fit_rowing_laps_synthetic.zip"),

    /**
     * Only in the data sets that name it, as the two after it ([newestKind], [shownSports],
     * [sportOn]).
     */
    OpenWater(
        "open_water_swimming",
        28,
        "Open water swim",
        "fit_walk_laps_synthetic.zip",
        strokeMeters = 2.1,
    ),
    Cycling("road_biking", 10, "Road ride", "fit_ride_synthetic.zip"),

    /** A sport outside the app's groups; only in the data sets that name it. */
    Skiing(
        "resort_skiing_snowboarding_ws",
        172,
        "Skiing",
        "fit_workout_synthetic.zip",
    ),
    ;

    /** The name of an activity of this sport that starts at [start]. */
    fun nameAt(start: LocalDateTime): String = title.format(
        when {
            start.hour < NOON -> DayPart.Morning
            start.hour < EVENING -> DayPart.Afternoon
            else -> DayPart.Evening
        },
    )

    companion object {
        private const val NOON = 12
        private const val EVENING = 17

        /** The sports that take turns in every account. */
        val ROTATION = entries - OpenWater - Cycling - Skiing
    }
}

/** The sport a data set gives its newest activity; null keeps the every-other-day rotation. */
fun newestKind(dataSet: QaDataSet): SyntheticActivityKind? = when (dataSet) {
    QaDataSet.RunWithLaps -> SyntheticActivityKind.Running

    QaDataSet.WakesurfSession,
    QaDataSet.FileNotSaved,
    QaDataSet.TwoWakesurfSessions,
    QaDataSet.ThreeWakesurfSessions,
    -> SyntheticActivityKind.Wakesurfing

    QaDataSet.RowingWithLaps -> SyntheticActivityKind.IndoorRowing

    QaDataSet.WalkWithIndoorLaps, QaDataSet.LongActivity -> SyntheticActivityKind.Walking

    QaDataSet.YardPoolSwim, QaDataSet.PoolSwim -> SyntheticActivityKind.LapSwimming

    QaDataSet.OpenWaterSwim -> SyntheticActivityKind.OpenWater

    QaDataSet.RoadRide, QaDataSet.NoHeartRate -> SyntheticActivityKind.Cycling

    QaDataSet.HikeWithSplits -> SyntheticActivityKind.Hiking

    QaDataSet.StrengthWorkout -> SyntheticActivityKind.Strength

    QaDataSet.SkiingDay, QaDataSet.BareActivity -> SyntheticActivityKind.Skiing

    QaDataSet.ShortActivity -> SyntheticActivityKind.Running

    else -> null
}

/**
 * The wakesurf session off the invented town ([QaPlace]): a track of its own, and the time and
 * distance of it.
 */
const val TOWN_SESSION_FIXTURE = "fit_wakesurf_town_synthetic.zip"

/**
 * The FIT file of [dataSet]'s newest activity when it is not its sport's own
 * ([SyntheticActivityKind.fitFixture]); null keeps the sport's.
 */
fun newestFitFixture(dataSet: QaDataSet): String? = when (dataSet) {
    QaDataSet.WalkWithIndoorLaps -> "fit_walk_indoor_synthetic.zip"
    QaDataSet.YardPoolSwim -> "fit_pool_yards_synthetic.zip"
    else -> null
}

/**
 * The distance (m) and the time in motion (s) of a synthetic FIT file, and the climb (m), calories
 * and top speed (m/s) where its charts or laps show them.
 */
data class FileTotals(
    val meters: Double,
    val seconds: Double,
    val climbMeters: Double? = null,
    val kcal: Int? = null,
    val maxSpeed: Double? = null,
) {
    val climbPerKm: Double? get() = climbMeters?.let { it * 1_000 / meters }
    val kcalPerHour: Double? get() = kcal?.let { it * 3_600 / seconds }
}

/**
 * The totals of the file of [kind] or its own [fixture], as `make_synthetic_fit.py` writes them, so
 * the summary of an activity agrees with its charts and laps; null for a file whose charts and laps
 * show neither a speed nor a distance of the whole activity.
 */
internal fun fileTotals(kind: SyntheticActivityKind, fixture: String): FileTotals? =
    if (kind == SyntheticActivityKind.OpenWater) null else FILE_TOTALS[fixture]

private val FILE_TOTALS = mapOf(
    "fit_run_5k_synthetic.zip" to FileTotals(5_230.0, 1_786.0, 25.0, kcal = 385),
    "fit_ride_synthetic.zip" to FileTotals(30_004.0, 4_142.0, 144.0, maxSpeed = 8.784),
    "fit_pool_1500_synthetic.zip" to FileTotals(1_500.0, 1_800.0),
    // 1,500 yd: five times the three intervals of the file.
    "fit_pool_yards_synthetic.zip" to FileTotals(1_371.6, 1_480.0),
    "fit_rowing_laps_synthetic.zip" to FileTotals(2_300.0, 565.0),
    "fit_walk_laps_synthetic.zip" to FileTotals(2_500.0, 2_000.0, 10.0),
    "fit_walk_indoor_synthetic.zip" to FileTotals(3_000.0, 2_400.0),
    "fit_hike_synthetic.zip" to FileTotals(3_380.0, 3_380.0, 100.0),
    // 13:11 with the drifting between the waves.
    TOWN_SESSION_FIXTURE to FileTotals(3_093.1, 791 * SyntheticActivity.MOVING_SHARE),
)

/** The average and the highest heart rate (bpm) in a synthetic FIT file. */
data class FileHeartRate(val average: Int, val highest: Int)

/**
 * The heart rate in the records or laps of [fixture], apart from [fileTotals]: a file can have a
 * heart rate and not be as long as the activity. Null for a file without any.
 */
internal fun fileHeartRate(fixture: String): FileHeartRate? = FILE_HEART_RATES[fixture]

private val FILE_HEART_RATES = mapOf(
    "fit_run_5k_synthetic.zip" to FileHeartRate(154, 166),
    "fit_ride_synthetic.zip" to FileHeartRate(140, 153),
    "fit_rowing_laps_synthetic.zip" to FileHeartRate(144, 160),
    "fit_walk_laps_synthetic.zip" to FileHeartRate(100, 100),
    "fit_walk_indoor_synthetic.zip" to FileHeartRate(100, 100),
    "fit_hike_synthetic.zip" to FileHeartRate(143, 150),
    "fit_workout_synthetic.zip" to FileHeartRate(148, 150),
    "fit_wakesurf_synthetic.zip" to FileHeartRate(99, 135),
    "fit_wakesurf_part2_synthetic.zip" to FileHeartRate(95, 123),
    "fit_wakesurf_part3_synthetic.zip" to FileHeartRate(101, 135),
    TOWN_SESSION_FIXTURE to FileHeartRate(104, 135),
)

/** How many sessions in a row the newest day of [dataSet] has: friends take turns on the board. */
fun newestSessions(dataSet: QaDataSet): Int = when (dataSet) {
    QaDataSet.TwoWakesurfSessions -> 2
    QaDataSet.ThreeWakesurfSessions -> 3
    else -> 1
}

/**
 * The activity as [count] sessions of one outing, newest first: the first at its own start, each
 * next one after a break, with its own numbers and FIT file.
 */
fun SyntheticActivity.asOuting(count: Int): List<SyntheticActivity> {
    var next = start
    return OUTING_SESSIONS.take(count).mapIndexed { i, (minutes, fixture) ->
        val session = copy(
            id = id + i * OUTING_ID_STEP,
            start = next,
            durationSeconds = minutes * 60.0,
            distanceMeters = minutes * 150.0,
            fitFixture = fixture,
            fileHeartRate = fileHeartRate(fixture),
        )
        next = next.plusMinutes(minutes + OUTING_BREAK_MINUTES)
        session
    }.reversed()
}

/** Length in minutes and FIT file of each session of an outing. */
private val OUTING_SESSIONS = listOf(
    44L to "fit_wakesurf_synthetic.zip",
    38L to "fit_wakesurf_part2_synthetic.zip",
    41L to "fit_wakesurf_part3_synthetic.zip",
)
private const val OUTING_BREAK_MINUTES = 21L

/** Keeps the ids of an outing apart from the one-a-day ids of the account. */
private const val OUTING_ID_STEP = 10_000L
