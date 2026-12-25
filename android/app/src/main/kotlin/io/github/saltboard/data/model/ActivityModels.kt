// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import io.github.saltboard.data.json.GInt
import io.github.saltboard.data.json.GLong
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.serialization.Serializable

/*
 * Units used by Garmin everywhere below: distance in meters, durations in seconds,
 * speed in meters per second, elevation in meters, calories in kcal, timestamps in epoch millis.
 */

@Serializable
data class ActivityType(
    val typeKey: String? = null,
    val typeId: GInt? = null,
    val parentTypeId: GInt? = null,
)

/** Item of `GET /activitylist-service/activities/search/activities?start&limit&startDate&endDate&activityType`. */
@Serializable
data class ActivityListItem(
    /**
     * Garmin's id; 0 when the row has none. A default instead of a required field, so one bad row
     * does not fail the whole page; lists and sweeps drop such rows.
     */
    val activityId: GLong = 0L,
    val activityName: String? = null,
    val activityType: ActivityType? = null,
    /** Local wall-clock start, e.g. `2031-03-04 18:06:51`. */
    val startTimeLocal: String? = null,
    val startTimeGMT: String? = null,
    val beginTimestamp: GLong? = null,
    val locationName: String? = null,
    val duration: Double? = null,
    val elapsedDuration: Double? = null,
    val movingDuration: Double? = null,
    val distance: Double? = null,
    val calories: Double? = null,
    /** Resting (BMR) part of [calories] in kcal; active calories = calories - bmrCalories. */
    val bmrCalories: Double? = null,
    val averageHR: Double? = null,
    val maxHR: Double? = null,
    val averageSpeed: Double? = null,
    val maxSpeed: Double? = null,
    val elevationGain: Double? = null,
    val elevationLoss: Double? = null,
    val steps: GInt? = null,
    val averageRunningCadenceInStepsPerMinute: Double? = null,
    val avgPower: Double? = null,
    val aerobicTrainingEffect: Double? = null,
    val anaerobicTrainingEffect: Double? = null,
    val trainingEffectLabel: String? = null,
    val activityTrainingLoad: Double? = null,
    val moderateIntensityMinutes: GInt? = null,
    val vigorousIntensityMinutes: GInt? = null,
    val lapCount: GInt? = null,
    val startLatitude: Double? = null,
    val startLongitude: Double? = null,
) {
    val typeKey: String get() = activityType?.typeKey ?: "other"

    /** Parsed [startTimeLocal], or null when missing/unparseable. */
    val startLocalDateTime: LocalDateTime? get() = parseGarminLocalDateTime(startTimeLocal)
}

/** `GET /activity-service/activity/{id}` */
@Serializable
data class Activity(
    val activityId: GLong? = null,
    val activityName: String? = null,
    val locationName: String? = null,
    val activityTypeDTO: ActivityType? = null,
    val timeZoneUnitDTO: TimeZoneUnit? = null,
    val summaryDTO: ActivitySummary? = null,
    val metadataDTO: ActivityMetadata? = null,
) {
    val typeKey: String get() = activityTypeDTO?.typeKey ?: "other"
}

@Serializable
data class TimeZoneUnit(val timeZone: String? = null)

/**
 * `metadataDTO` of an activity. The Personal API gives only the device maker (`GARMIN`), no model and no
 * `deviceId`; the model is in the FIT file.
 */
@Serializable
data class ActivityMetadata(val manufacturer: String? = null)

/** `summaryDTO` of an activity: the key stats. Swim fields only exist for swims, power for power meters, etc. */
@Serializable
data class ActivitySummary(
    val startTimeLocal: String? = null,
    val startTimeGMT: String? = null,
    val distance: Double? = null,
    val duration: Double? = null,
    val movingDuration: Double? = null,
    val elapsedDuration: Double? = null,
    val elevationGain: Double? = null,
    val elevationLoss: Double? = null,
    val maxElevation: Double? = null,
    val minElevation: Double? = null,
    val averageSpeed: Double? = null,
    val averageMovingSpeed: Double? = null,
    val maxSpeed: Double? = null,
    val calories: Double? = null,
    /** Resting (BMR) part of [calories]; active calories = calories - bmrCalories. */
    val bmrCalories: Double? = null,
    val averageHR: Double? = null,
    val maxHR: Double? = null,
    val minHR: Double? = null,
    val averageRunCadence: Double? = null,
    val maxRunCadence: Double? = null,
    val averagePower: Double? = null,
    val maxPower: Double? = null,
    val normalizedPower: Double? = null,
    val steps: GInt? = null,
    val strideLength: Double? = null,
    val trainingEffect: Double? = null,
    val anaerobicTrainingEffect: Double? = null,
    val trainingEffectLabel: String? = null,
    val aerobicTrainingEffectMessage: String? = null,
    val activityTrainingLoad: Double? = null,
    val moderateIntensityMinutes: GInt? = null,
    val vigorousIntensityMinutes: GInt? = null,
    val averageSWOLF: Double? = null,
    val totalNumberOfStrokes: Double? = null,
    val averageSwimCadence: Double? = null,
    val averageStrokeDistance: Double? = null,
    val averageTemperature: Double? = null,
    val minTemperature: Double? = null,
    val maxTemperature: Double? = null,
    val startLatitude: Double? = null,
    val startLongitude: Double? = null,
    val endLatitude: Double? = null,
    val endLongitude: Double? = null,
    val differenceBodyBattery: GInt? = null,
    val waterEstimated: Double? = null,
) {
    val startLocalDateTime: LocalDateTime? get() = parseGarminLocalDateTime(startTimeLocal)

    /**
     * Garmin's own elevation is unreliable: [minElevation] at or below -499 m means the watch
     * logged invalid altitude (the FIT altitude offset is -500 m, so "no value" decodes to -500 m),
     * and the gain and loss then add up the swings to it (e.g. 1,862 m on a flat 6 km walk). Water
     * sports report -500 m as "no data" and show no elevation anyway.
     */
    val elevationUnreliable: Boolean
        get() = minElevation?.let { it <= MIN_VALID_ELEVATION_M } == true

    companion object {
        /** Lowest believable elevation (m); the lowest dry land is about -430 m. */
        const val MIN_VALID_ELEVATION_M = -499.0
    }
}

/** `GET /activity-service/activity/{id}/details`: metric series and GPS track. */
@Serializable
data class ActivityDetails(
    val activityId: GLong? = null,
    val detailsAvailable: Boolean? = null,
    val metricDescriptors: List<MetricDescriptor>? = null,
    val activityDetailMetrics: List<MetricRow>? = null,
    val geoPolylineDTO: GeoPolyline? = null,
) {
    /** Keys of the series present in this activity (e.g. `directHeartRate`, `sumElapsedDuration`). */
    val metricKeys: Set<String> get() = metricDescriptors.orEmpty().mapNotNull { it.key }.toSet()

    /**
     * The raw series for [key], one value per row (null where the device recorded nothing).
     * Series are resolved BY KEY: their position differs between activities.
     */
    fun series(key: String): List<Double?>? {
        val index = metricDescriptors?.firstOrNull { it.key == key }?.metricsIndex ?: return null
        return activityDetailMetrics.orEmpty().map { it.metrics?.getOrNull(index) }
    }

    /** Pairs of ([xKey], [yKey]) values where both are present, e.g. HR against elapsed time. */
    fun xy(xKey: String, yKey: String): List<Pair<Double, Double>> {
        val xs = series(xKey) ?: return emptyList()
        val ys = series(yKey) ?: return emptyList()
        return xs.zip(ys).mapNotNull { (x, y) -> if (x != null && y != null) x to y else null }
    }

    /** Valid GPS points of the track, in order. Empty for indoor activities. */
    fun track(): List<GeoPoint> = geoPolylineDTO?.polyline.orEmpty()
        .filter { it.valid != false && it.lat != null && it.lon != null }

    val hasTrack: Boolean get() = track().size >= 2

    companion object {
        const val KEY_HEART_RATE = "directHeartRate"
        const val KEY_SPEED = "directSpeed"
        const val KEY_ELEVATION = "directElevation"
        const val KEY_CADENCE = "directRunCadence"
        const val KEY_POWER = "directPower"
        const val KEY_TIMESTAMP = "directTimestamp"
        const val KEY_ELAPSED = "sumElapsedDuration"
        const val KEY_DURATION = "sumDuration"
        const val KEY_DISTANCE = "sumDistance"
        const val KEY_LATITUDE = "directLatitude"
        const val KEY_LONGITUDE = "directLongitude"
    }
}

@Serializable
data class MetricDescriptor(
    val key: String? = null,
    val metricsIndex: GInt? = null,
    val unit: MetricUnit? = null,
)

@Serializable
data class MetricUnit(val key: String? = null, val factor: Double? = null)

@Serializable
data class MetricRow(val metrics: List<Double?>? = null)

@Serializable
data class GeoPolyline(
    val minLat: Double? = null,
    val maxLat: Double? = null,
    val minLon: Double? = null,
    val maxLon: Double? = null,
    val startPoint: GeoPoint? = null,
    val endPoint: GeoPoint? = null,
    val polyline: List<GeoPoint>? = null,
)

@Serializable
data class GeoPoint(
    val lat: Double? = null,
    val lon: Double? = null,
    val altitude: Double? = null,
    val time: GLong? = null,
    val speed: Double? = null,
    val valid: Boolean? = null,
)

private val GARMIN_LOCAL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

/** Garmin uses both `2031-03-04 18:06:51` (lists) and `2031-03-04T18:06:51.0` (summaries). */
fun parseGarminLocalDateTime(value: String?): LocalDateTime? {
    if (value.isNullOrBlank()) return null
    return runCatching { LocalDateTime.parse(value, GARMIN_LOCAL) }
        .recoverCatching { LocalDateTime.parse(value.replace(' ', 'T')) }
        .getOrNull()
}

/** Garmin's UTC text (`2026-12-04T05:25:00.0`, `2026-12-04 05:25:00`) as an instant. */
fun parseGarminUtc(value: String?): Instant? =
    parseGarminLocalDateTime(value)?.toInstant(ZoneOffset.UTC)
