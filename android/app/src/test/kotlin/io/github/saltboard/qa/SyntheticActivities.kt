// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.HeartRateZones
import io.github.saltboard.data.model.TimeZoneUnit
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * One made-up activity of a [SyntheticAccount]. No start position and no details with GPS: the
 * map draws the made-up track of its synthetic FIT file ([fitFixture], by default its sport's
 * [SyntheticActivityKind.fitFixture]), where that file has one.
 */
data class SyntheticActivity(
    val id: Long,
    val type: SyntheticActivityKind,
    val start: LocalDateTime,
    val durationSeconds: Double,
    val distanceMeters: Double?,
    val fitFixture: String = type.fitFixture,
) {
    /** The activity as Garmin's activity list answers it, started in [zone]. */
    fun listItem(zone: ZoneId): ActivityListItem = ActivityListItem(
        activityId = id,
        activityName = type.title,
        activityType = ActivityType(type.typeKey, type.typeId, type.parentTypeId),
        startTimeLocal = start.format(GARMIN_LOCAL),
        startTimeGMT = start.atZone(zone).withZoneSameInstant(ZoneOffset.UTC).format(GARMIN_LOCAL),
        beginTimestamp = start.atZone(zone).toInstant().toEpochMilli(),
        duration = durationSeconds,
        elapsedDuration = durationSeconds + 120,
        movingDuration = durationSeconds - 60,
        distance = distanceMeters,
        calories = durationSeconds / 6,
        averageHR = 138.0,
        maxHR = 171.0,
        averageSpeed = distanceMeters?.let { it / durationSeconds },
        maxSpeed = distanceMeters?.let { 1.6 * it / durationSeconds },
        elevationGain = distanceMeters?.let { 40.0 },
        elevationLoss = distanceMeters?.let { 38.0 },
        aerobicTrainingEffect = 3.1,
        anaerobicTrainingEffect = 1.2,
        moderateIntensityMinutes = 20,
        vigorousIntensityMinutes = 15,
    )

    /** The activity as Garmin's activity details answer it, started in [zone]. */
    fun model(zone: ZoneId): Activity = with(listItem(zone)) {
        Activity(
            activityId = activityId,
            activityName = activityName,
            activityTypeDTO = activityType,
            timeZoneUnitDTO = TimeZoneUnit(zone.id),
            summaryDTO = ActivitySummary(
                startTimeLocal = startTimeLocal,
                startTimeGMT = startTimeGMT,
                distance = distance,
                duration = duration,
                movingDuration = movingDuration,
                elapsedDuration = elapsedDuration,
                elevationGain = elevationGain,
                elevationLoss = elevationLoss,
                averageSpeed = averageSpeed,
                averageMovingSpeed = averageSpeed,
                maxSpeed = maxSpeed,
                calories = calories,
                averageHR = averageHR,
                maxHR = maxHR,
                minHR = 92.0,
                trainingEffect = aerobicTrainingEffect,
                anaerobicTrainingEffect = anaerobicTrainingEffect,
                moderateIntensityMinutes = moderateIntensityMinutes,
                vigorousIntensityMinutes = vigorousIntensityMinutes,
                averageStrokeDistance = type.strokeMeters,
            ),
        )
    }

    private companion object {
        val GARMIN_LOCAL: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}

/** The sports of the data sets, each with a synthetic FIT file of the test fixtures. */
enum class SyntheticActivityKind(
    val typeKey: String,
    val typeId: Int,
    val title: String,
    val fitFixture: String,
    val parentTypeId: Int? = null,
    /** Meters per stroke, for swims. */
    val strokeMeters: Double? = null,
) {
    Running("running", 1, "Morning run", "fit_run_laps_synthetic.zip"),
    Walking("walking", 9, "Evening walk", "fit_walk_laps_synthetic.zip"),
    Wakesurfing(
        "wakesurfing",
        244,
        "Wakesurf",
        "fit_wakesurf_synthetic.zip",
        parentTypeId = 228,
    ),
    LapSwimming(
        "lap_swimming",
        27,
        "Pool swim",
        "fit_pool_synthetic.zip",
        strokeMeters = 1.85,
    ),
    Strength("strength_training", 13, "Strength", "fit_workout_synthetic.zip"),
    Hiking("hiking", 3, "Hike", "fit_hike_synthetic.zip"),

    /** A rowing machine session: indoor, without GPS, with 500 m laps in its FIT file. */
    IndoorRowing("indoor_rowing", 160, "Indoor rowing", "fit_rowing_laps_synthetic.zip"),
}

/**
 * The FIT file of [dataSet]'s newest activity when it is not its sport's own
 * ([SyntheticActivityKind.fitFixture]); null keeps the sport's.
 */
fun newestFitFixture(dataSet: QaDataSet): String? = when (dataSet) {
    QaDataSet.WalkWithIndoorLaps -> "fit_walk_indoor_synthetic.zip"
    QaDataSet.YardPoolSwim -> "fit_pool_yards_synthetic.zip"
    else -> null
}

/** The heart rate zones of every synthetic account: by maximum heart rate, 186 bpm. */
val SYNTHETIC_HEART_RATE_ZONES: List<HeartRateZones> = listOf(
    HeartRateZones(
        sport = "DEFAULT",
        trainingMethod = "HR_MAX",
        maxHeartRateUsed = 186,
        zone1Floor = 93,
        zone2Floor = 112,
        zone3Floor = 130,
        zone4Floor = 149,
        zone5Floor = 167,
    ),
)
