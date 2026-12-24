// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.data.model.FitnessAgeComponent
import java.time.LocalDate

/**
 * What Garmin's fitness age of [date] is based on (the fitness age detail's "What Garmin looks
 * at"): made-up vigorous activity, the day's [restingHr] and this body's fat from the latest
 * weigh-in, one every [weighEvery] days.
 */
internal fun SyntheticBody.fitnessComponents(
    date: LocalDate,
    restingHr: Int,
    weighEvery: Long,
): Map<String, FitnessAgeComponent> = mapOf(
    "vigorousMinutesAvg" to FitnessAgeComponent(
        value = 55.0,
        targetValue = 75.0,
        priority = 1,
        numOfWeeksForIm = 6,
    ),
    "bodyFat" to FitnessAgeComponent(
        value = fat,
        priority = 2,
        lastMeasurementDate = "${date.minusDays(date.toEpochDay() % weighEvery)}",
    ),
    "vigorousDaysAvg" to FitnessAgeComponent(
        value = 2.0,
        targetValue = 3.0,
        priority = 3,
        numOfWeeksForIm = 6,
    ),
    "rhr" to FitnessAgeComponent(value = restingHr.toDouble(), priority = 4),
)

/** Garmin's word for a sleep [score]. */
internal fun sleepQualifier(score: Int): String = when {
    score >= 90 -> "EXCELLENT"
    score >= 80 -> "GOOD"
    score >= 60 -> "FAIR"
    else -> "POOR"
}
