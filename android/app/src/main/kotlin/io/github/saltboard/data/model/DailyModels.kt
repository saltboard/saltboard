// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import io.github.saltboard.data.json.GInt
import java.time.Instant
import kotlinx.serialization.Serializable

/*
 * Models for the user-summary service. Only the fields the screens use are declared; everything
 * else is ignored. All fields are nullable: Garmin omits or nulls them freely.
 * Field names verified against the response shapes in fixtures/personal-api.
 */

/** `GET /usersummary-service/usersummary/daily?calendarDate=YYYY-MM-DD` */
@Serializable
data class DailySummary(
    val calendarDate: String? = null,
    val totalSteps: GInt? = null,
    val dailyStepGoal: GInt? = null,
    val totalDistanceMeters: GInt? = null,
    val activeKilocalories: Double? = null,
    val bmrKilocalories: Double? = null,
    val totalKilocalories: Double? = null,
    val moderateIntensityMinutes: GInt? = null,
    val vigorousIntensityMinutes: GInt? = null,
    val intensityMinutesGoal: GInt? = null,
    val restingHeartRate: GInt? = null,
    val minHeartRate: GInt? = null,
    val maxHeartRate: GInt? = null,
    val bodyBatteryHighestValue: GInt? = null,
    val bodyBatteryLowestValue: GInt? = null,
    val bodyBatteryMostRecentValue: GInt? = null,
    val bodyBatteryChargedValue: GInt? = null,
    val bodyBatteryDrainedValue: GInt? = null,
    val averageStressLevel: GInt? = null,
    val maxStressLevel: GInt? = null,
    val stressQualifier: String? = null,
    val restStressPercentage: Double? = null,
    val lowStressPercentage: Double? = null,
    val mediumStressPercentage: Double? = null,
    val highStressPercentage: Double? = null,
    val averageSpo2: Double? = null,
    val lowestSpo2: GInt? = null,
    val floorsAscended: Double? = null,
    val activeSeconds: GInt? = null,
    /**
     * False when Garmin has no watch data for the day (a record of zeros or nulls),
     * docs/ux-empty-states.md section 3.
     */
    val includesWellnessData: Boolean? = null,
    /**
     * Where the day's wellness data ends, UTC (`2026-12-04T05:25:00.0`): midnight for a whole day,
     * an earlier time today. Tells whether the summary already includes
     * a newly listed activity (StepsSyncCheck, docs/ux-home.md section 5.9).
     */
    val wellnessEndTimeGmt: String? = null,
    /** Last watch sync (UTC); `null` in the Personal API's fixtures. */
    val lastSyncTimestampGMT: String? = null,
) {
    /** Garmin's intensity minutes: vigorous minutes count double. */
    val intensityMinutes: Int?
        get() = if (moderateIntensityMinutes == null && vigorousIntensityMinutes == null) {
            null
        } else {
            (moderateIntensityMinutes ?: 0) + 2 * (vigorousIntensityMinutes ?: 0)
        }

    /** How far the data reaches; null when Garmin does not say. */
    val coveredUntil: Instant?
        get() = listOfNotNull(
            parseGarminUtc(wellnessEndTimeGmt),
            parseGarminUtc(lastSyncTimestampGMT),
        ).maxOrNull()
}

/**
 * One day of `GET /usersummary-service/v2/dailysummaries?startDate&endDate` (wrapped in
 * `{"data": [...]}`).
 */
@Serializable
data class DailySummaryV2(
    val calendarDate: String? = null,
    val bodyBattery: BodyBatteryV2? = null,
    val calories: CaloriesV2? = null,
    val heartRate: HeartRateV2? = null,
    val intensityMinutes: IntensityMinutesV2? = null,
    val movement: MovementV2? = null,
    val pulseOx: ValueStatsV2? = null,
    val stress: StressV2? = null,
    val includesWellnessData: Boolean? = null,
) {
    /**
     * True when the day holds watch data: not marked `includesWellnessData: false`, with steps,
     * intensity minutes or Body Battery. A missing record, all-null counters and the flag off all
     * read as "no data" (docs/ux-empty-states.md section 3). Shared by Today's 28-day context and
     * the Trends "new user" check.
     */
    val hasWellnessData: Boolean
        get() = includesWellnessData != false &&
            (
                movement?.steps?.value != null || intensityMinutes?.total != null ||
                    bodyBattery?.latestValue != null || bodyBattery?.maxValue != null
                )
}

@Serializable
data class BodyBatteryV2(
    val maxValue: GInt? = null,
    val minValue: GInt? = null,
    val latestValue: GInt? = null,
    /** Garmin's Body Battery events of the day (sleep, naps, activities, stress, recovery). */
    val activityEvents: List<BodyBatteryEventV2>? = null,
) {
    /**
     * The overnight charge of the night that ends on this day (the wake-up day): the sum of the
     * day's `SLEEP` events' impact, so a sleep split in two counts whole; naps (`NAP`) and the
     * day's other charging (`chargedValue` includes rest and recovery) are left out. Null when
     * the day has no sleep event (a night without the watch is missing, never 0).
     */
    val overnightCharge: Int?
        get() = activityEvents.orEmpty()
            .filter { it.eventType == SLEEP_EVENT }
            .mapNotNull { it.bodyBatteryImpact }
            .takeIf { it.isNotEmpty() }
            ?.sum()
}

/** The type of a night's event in [BodyBatteryV2.activityEvents]. */
private const val SLEEP_EVENT = "SLEEP"

/** One Body Battery event of [BodyBatteryV2.activityEvents]: its type and its impact (points). */
@Serializable
data class BodyBatteryEventV2(val eventType: String? = null, val bodyBatteryImpact: GInt? = null)

@Serializable
data class CaloriesV2(val burnedActive: Double? = null, val burnedTotal: Double? = null)

@Serializable
data class HeartRateV2(val maxValue: GInt? = null, val restingValue: GInt? = null)

@Serializable
data class IntensityMinutesV2(
    val goal: GInt? = null,
    val moderate: GInt? = null,
    val vigorous: GInt? = null,
) {
    /** Vigorous minutes count double (Garmin's definition). */
    val total: Int? get() = if (moderate == null &&
        vigorous == null
    ) {
        null
    } else {
        (moderate ?: 0) + VIGOROUS_TIMES * (vigorous ?: 0)
    }

    companion object {
        /** How often a vigorous minute counts in [total]. */
        const val VIGOROUS_TIMES = 2
    }
}

@Serializable
data class MovementV2(val steps: GoalValueV2? = null, val floorsAscended: GoalValueV2? = null)

@Serializable
data class GoalValueV2(
    val value: Double? = null,
    val goal: Double? = null,
    val distanceInMeters: Double? = null,
)

@Serializable
data class ValueStatsV2(val avgValue: Double? = null, val minValue: Double? = null)

@Serializable
data class StressV2(
    val avgLevel: GInt? = null,
    val maxLevel: GInt? = null,
    val qualifier: String? = null,
    val uncategorizedProportion: Double? = null,
)
