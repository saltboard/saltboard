// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import io.github.saltboard.data.json.GInt
import io.github.saltboard.data.json.GLong
import io.github.saltboard.data.json.doubleOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement

/** A point of an intraday series. [timestampMs] is epoch milliseconds (UTC). */
data class TimedValue(val timestampMs: Long, val value: Double)

/**
 * Garmin sends intraday series as `[[timestamp, value, ...], ...]` plus a descriptor list that
 * says which column holds what. Rows with a null value are skipped.
 */
internal fun parseSeries(
    rows: List<JsonArray>?,
    timestampIndex: Int,
    valueIndex: Int,
): List<TimedValue> = rows.orEmpty().mapNotNull { row ->
    val ts = row.getOrNull(timestampIndex).doubleOrNull() ?: return@mapNotNull null
    val value = row.getOrNull(valueIndex).doubleOrNull() ?: return@mapNotNull null
    TimedValue(ts.toLong(), value)
}

// ---------------------------------------------------------------- HRV

/** `GET /hrv-service/hrv/{date}` */
@Serializable
data class HrvDay(
    val hrvSummary: HrvSummary? = null,
    val hrvReadings: List<HrvReading>? = null,
    val sleepStartTimestampGMT: String? = null,
    val sleepEndTimestampGMT: String? = null,
)

/** `GET /hrv-service/hrv/daily/{from}/{to}` */
@Serializable
data class HrvRange(val hrvSummaries: List<HrvSummary>? = null)

/** `status` is one of BALANCED, UNBALANCED, LOW, POOR, NONE. Values in milliseconds. */
@Serializable
data class HrvSummary(
    val calendarDate: String? = null,
    val weeklyAvg: GInt? = null,
    val lastNightAvg: GInt? = null,
    val lastNight5MinHigh: GInt? = null,
    val status: String? = null,
    val feedbackPhrase: String? = null,
    val baseline: HrvBaseline? = null,
)

@Serializable
data class HrvBaseline(
    val lowUpper: GInt? = null,
    val balancedLow: GInt? = null,
    val balancedUpper: GInt? = null,
    val markerValue: Double? = null,
)

@Serializable
data class HrvReading(
    val hrvValue: GInt? = null,
    val readingTimeGMT: String? = null,
    val readingTimeLocal: String? = null,
)

// ---------------------------------------------------------------- Heart rate

/** `GET /wellness-service/wellness/dailyHeartRate?date=` */
@Serializable
data class HeartRateDay(
    val calendarDate: String? = null,
    val restingHeartRate: GInt? = null,
    val minHeartRate: GInt? = null,
    val maxHeartRate: GInt? = null,
    val lastSevenDaysAvgRestingHeartRate: GInt? = null,
    val heartRateValueDescriptors: List<IndexedKey>? = null,
    val heartRateValues: List<JsonArray>? = null,
) {
    /** All-day heart rate (about one sample every 2 minutes), nulls removed. */
    fun samples(): List<TimedValue> {
        val ts = heartRateValueDescriptors?.firstOrNull { it.key == "timestamp" }?.index ?: 0
        val hr = heartRateValueDescriptors?.firstOrNull { it.key == "heartrate" }?.index ?: 1
        return parseSeries(heartRateValues, ts, hr)
    }
}

@Serializable
data class IndexedKey(val index: GInt? = null, val key: String? = null)

// ---------------------------------------------------------------- Body Battery

/** Item of `GET /wellness-service/wellness/bodyBattery/reports/daily?startDate&endDate` (max 31 days). */
@Serializable
data class BodyBatteryDay(
    val date: String? = null,
    val charged: GInt? = null,
    val drained: GInt? = null,
    val bodyBatteryValueDescriptorDTOList: List<BodyBatteryDescriptor>? = null,
    val bodyBatteryValuesArray: List<JsonArray>? = null,
    val bodyBatteryActivityEvent: List<BodyBatteryEvent>? = null,
) {
    /** Body Battery level over the day (sparse: Garmin sends a few points per day here). */
    fun samples(): List<TimedValue> {
        val d = bodyBatteryValueDescriptorDTOList.orEmpty()
        val ts =
            d.firstOrNull {
                it.bodyBatteryValueDescriptorKey == "timestamp"
            }?.bodyBatteryValueDescriptorIndex
                ?: 0
        val level =
            d.firstOrNull {
                it.bodyBatteryValueDescriptorKey == "bodyBatteryLevel"
            }?.bodyBatteryValueDescriptorIndex
                ?: 1
        return parseSeries(bodyBatteryValuesArray, ts, level)
    }

    val highest: Int? get() = samples().maxOfOrNull { it.value }?.toInt()
    val lowest: Int? get() = samples().minOfOrNull { it.value }?.toInt()
}

@Serializable
data class BodyBatteryDescriptor(
    val bodyBatteryValueDescriptorIndex: GInt? = null,
    val bodyBatteryValueDescriptorKey: String? = null,
)

@Serializable
data class BodyBatteryEvent(
    val eventType: String? = null,
    val eventStartTimeGmt: String? = null,
    val durationInMilliseconds: GLong? = null,
    val bodyBatteryImpact: GInt? = null,
)

// ---------------------------------------------------------------- SpO2

/** `GET /wellness-service/wellness/daily/spo2acclimation/{date}` (intraday arrays are not modelled). */
@Serializable
data class Spo2Day(
    val calendarDate: String? = null,
    val averageSpO2: Double? = null,
    val lowestSpO2: GInt? = null,
    val latestSpO2: GInt? = null,
    val avgSleepSpO2: Double? = null,
    val lastSevenDaysAvgSpO2: Double? = null,
)

/** Untyped payload, for endpoints that have no model yet (e.g. wellness activities). */
typealias RawJson = JsonElement
