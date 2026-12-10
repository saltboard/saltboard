// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import io.github.saltboard.data.json.GInt
import io.github.saltboard.data.json.GLong
import kotlinx.serialization.Serializable

/**
 * One night of sleep. The Personal API returns these fields FLAT at the top level of
 * `GET /sleep-service/sleep/dailySleep?date=` and as list items of
 * `GET /sleep-service/sleep/dailySleepSummariesByDate?startDate&endDate` (max 31 days).
 * Timestamps are epoch milliseconds; the `Local` ones are shifted by the user's UTC offset.
 */
@Serializable
data class DailySleep(
    val calendarDate: String? = null,
    val sleepTimeSeconds: GInt? = null,
    val napTimeSeconds: GInt? = null,
    val deepSleepSeconds: GInt? = null,
    val lightSleepSeconds: GInt? = null,
    val remSleepSeconds: GInt? = null,
    val awakeSleepSeconds: GInt? = null,
    val unmeasurableSleepSeconds: GInt? = null,
    val awakeCount: GInt? = null,
    val sleepStartTimestampGMT: GLong? = null,
    val sleepEndTimestampGMT: GLong? = null,
    val sleepStartTimestampLocal: GLong? = null,
    val sleepEndTimestampLocal: GLong? = null,
    val avgHeartRate: Double? = null,
    val avgSleepStress: Double? = null,
    val averageSpO2Value: Double? = null,
    val lowestSpO2Value: GInt? = null,
    val averageRespirationValue: Double? = null,
    val sleepScores: SleepScores? = null,
    val sleepScoreFeedback: String? = null,
    val sleepScoreInsight: String? = null,
    val sleepNeed: SleepNeed? = null,
    /** Garmin's sleep need for the coming night (`calendarDate` = the next day). */
    val nextSleepNeed: SleepNeed? = null,
    /** Garmin's timing check of the last sleep (Sleep coach card, docs/ux-sleep-coach.md). */
    val sleepAlignment: SleepAlignment? = null,
    val deviceRemCapable: Boolean? = null,
) {
    val score: Int? get() = sleepScores?.overall?.value
    val scoreQualifier: String? get() = sleepScores?.overall?.qualifierKey

    /** True when the payload holds an actual night (Garmin returns an object with nulls for nights without data). */
    val hasData: Boolean get() = (sleepTimeSeconds ?: 0) > 0
}

@Serializable
data class SleepScores(
    val overall: SleepScore? = null,
    val totalDuration: SleepScore? = null,
    val deepPercentage: SleepScore? = null,
    val lightPercentage: SleepScore? = null,
    val remPercentage: SleepScore? = null,
    val awakeCount: SleepScore? = null,
    val restlessness: SleepScore? = null,
    val stress: SleepScore? = null,
)

/** `qualifierKey` is one of EXCELLENT, GOOD, FAIR, POOR. */
@Serializable
data class SleepScore(
    val value: GInt? = null,
    val qualifierKey: String? = null,
    val optimalStart: Double? = null,
    val optimalEnd: Double? = null,
)

/**
 * Garmin's sleep need ("Sleep Coach") in minutes: [actual] is the need for the night, [baseline]
 * the user's usual need ([actual] − [baseline] is Garmin Connect's "−20m"). The adjustment fields
 * are Garmin enum keys (e.g. `NO_CHANGE`, `DECREASING`, `INCREASING`); unknown keys are never
 * shown raw.
 */
@Serializable
data class SleepNeed(
    val calendarDate: String? = null,
    val actual: GInt? = null,
    val baseline: GInt? = null,
    val feedback: String? = null,
    val sleepHistoryAdjustment: String? = null,
    val hrvAdjustment: String? = null,
    val napAdjustment: String? = null,
    val trainingFeedback: String? = null,
    /**
     * Garmin's suggested bedtime window in minutes after local midnight of the wake-up day
     * (negative = the evening before; may pass 1,440). Verified against Garmin Connect
     * (docs/ux-sleep-coach.md §1).
     */
    val recommendedBedtimeStartMins: GInt? = null,
    val recommendedBedtimeEndMins: GInt? = null,
)

/**
 * Garmin's sleep timing check: [status] (`ALIGNED` / `NOT_ALIGNED`; other keys are not shown) and
 * the optimal sleep window, its midpoint and the last sleep's midpoint, in minutes after local
 * midnight (negative = before).
 */
@Serializable
data class SleepAlignment(
    val calendarDate: String? = null,
    val status: String? = null,
    val optimalSleepWindowStartMins: GInt? = null,
    val optimalSleepWindowEndMins: GInt? = null,
    val optimalSleepWindowMidpointMins: GInt? = null,
    val lastSleepMidpointMins: GInt? = null,
    val sleepNeedBaselineMins: GInt? = null,
)
