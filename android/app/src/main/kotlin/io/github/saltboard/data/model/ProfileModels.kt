// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import io.github.saltboard.data.json.GInt
import io.github.saltboard.data.json.GLong
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------- VO2max

/** Item of `GET /metrics-service/metrics/maxmet/daily/{start}/{end}`. */
@Serializable
data class MaxMetDay(val generic: MaxMetValue? = null, val cycling: MaxMetValue? = null)

@Serializable
data class MaxMetValue(
    val calendarDate: String? = null,
    val sport: String? = null,
    val vo2MaxPreciseValue: Double? = null,
    val vo2MaxValue: Double? = null,
)

// ---------------------------------------------------------------- Fitness age

/**
 * `GET /fitnessage-service/fitnessage/v2/{date}`: Garmin's fitness age (decimal years) and what it
 * is based on. One day per call (there is no range endpoint).
 */
@Serializable
data class FitnessAge(
    val fitnessAge: Double? = null,
    val chronologicalAge: GInt? = null,
    val achievableFitnessAge: Double? = null,
    /**
     * Inputs by Garmin's key: `rhr`, `vigorousMinutesAvg`, `vigorousDaysAvg`, `bodyFat` or `bmi`.
     */
    val components: Map<String, FitnessAgeComponent>? = null,
)

/**
 * One input of [FitnessAge]. [value] is in the component's unit (bpm, minutes or days per week, %
 * body fat, BMI); [targetValue] is Garmin's target. [priority] orders the components (1 = first);
 * [numOfWeeksForIm] is the averaging window of the vigorous-activity inputs.
 */
@Serializable
data class FitnessAgeComponent(
    val value: Double? = null,
    val targetValue: Double? = null,
    val priority: GInt? = null,
    val stale: Boolean? = null,
    val numOfWeeksForIm: GInt? = null,
    /** `YYYY-MM-DD` of the reading (body fat / BMI). */
    val lastMeasurementDate: String? = null,
)

// ---------------------------------------------------------------- Weight

/**
 * One weigh-in. [weight] and [muscleMass] are in GRAMS. [date] is local epoch millis.
 */
@Serializable
data class WeightEntry(
    val calendarDate: String? = null,
    val date: GLong? = null,
    val timestampGMT: GLong? = null,
    val weight: Double? = null,
    val bmi: Double? = null,
    val bodyFat: Double? = null,
    val bodyWater: Double? = null,
    val muscleMass: Double? = null,
) {
    val weightKg: Double? get() = weight?.div(1000.0)

    /**
     * Local wall-clock time of the weigh-in. [date] is the local time written as epoch millis, so
     * it is read as UTC (shifting it into a zone again moves late weigh-ins into the next day).
     */
    val localDateTime: LocalDateTime?
        get() = date?.let { Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDateTime() }

    /** The weigh-in's own day: [calendarDate], else the day of [localDateTime]. */
    val localDate: LocalDate?
        get() = calendarDate?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: localDateTime?.toLocalDate()
}

/**
 * `GET /weight-service/weight/range/{start}/{end}?includeAll=true`. A range without weigh-ins
 * answers 200 with an empty [dailyWeightSummaries]; the summaries come newest first.
 */
@Serializable
data class WeightRange(
    val dailyWeightSummaries: List<DailyWeightSummary>? = null,
    /**
     * The latest weigh-in before the range's first day, but only within about 31 days of it
     * (measured on the live API, #46): null means no weigh-in in those 31 days, never "no weigh-ins
     * at all". Older ones are found by [io.github.saltboard.data.repository.WeighInSearch]. A
     * placeholder with null fields is no weigh-in
     * ([io.github.saltboard.data.repository.LatestWeighIn.isReal]).
     */
    val previousDateWeight: WeightEntry? = null,
    /** The first weigh-in after the range's last day, if any. */
    val nextDateWeight: WeightEntry? = null,
) {
    /** Every weigh-in of the range, oldest first. */
    fun entries(): List<WeightEntry> = dailyWeightSummaries.orEmpty()
        .flatMap { it.allWeightMetrics ?: listOfNotNull(it.latestWeight) }
        .sortedBy { it.date ?: 0L }
}

/**
 * Weigh-ins of a range, oldest first, and [previous], the latest real weigh-in before the range
 * (an earlier weigh-in of the same request bucket, else Garmin's `previousDateWeight`), so "vs
 * ‹date›" needs no extra call. Null when there is none in the bucket or the ~31 days Garmin looks
 * back; an older one needs [io.github.saltboard.data.repository.WeighInSearch].
 */
data class WeightHistory(val entries: List<WeightEntry>, val previous: WeightEntry?)

@Serializable
data class DailyWeightSummary(
    val latestWeight: WeightEntry? = null,
    val allWeightMetrics: List<WeightEntry>? = null,
)
