// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.data.model.CaloriesV2
import io.github.saltboard.data.model.IntensityMinutesV2
import java.time.LocalDate

/** What is known of the two parts of a day's calories and intensity minutes. */
internal enum class QaParts {
    Both,

    /** The totals alone: no active calories and no vigorous minutes. */
    Unknown,

    /** Moderate minutes alone, and calories at rest alone. */
    OnePart,

    /** Vigorous minutes alone, and calories at rest alone. */
    OtherPart,

    /** No intensity minutes, which is a known 0, and active calories without a total. */
    Zero,
    ;

    fun calories(active: Double, resting: Double): CaloriesV2 = when (this) {
        Both -> CaloriesV2(burnedActive = active, burnedTotal = active + resting)
        Unknown -> CaloriesV2(burnedActive = null, burnedTotal = active + resting)
        OnePart, OtherPart -> CaloriesV2(burnedActive = 0.0, burnedTotal = resting)
        Zero -> CaloriesV2(burnedActive = active, burnedTotal = null)
    }

    fun intensity(moderate: Int, vigorous: Int): IntensityMinutesV2 = when (this) {
        Both -> IntensityMinutesV2(moderate = moderate, vigorous = vigorous)
        Unknown -> IntensityMinutesV2(moderate = moderate, vigorous = null)
        OnePart -> IntensityMinutesV2(moderate = moderate, vigorous = 0)
        OtherPart -> IntensityMinutesV2(moderate = 0, vigorous = vigorous)
        Zero -> IntensityMinutesV2(moderate = 0, vigorous = 0)
    }
}

/** What [date] is in the data set: four different days in every seven, never today. */
internal fun QaDataSet.parts(date: LocalDate, today: LocalDate): QaParts =
    if (this != QaDataSet.UnknownParts || date == today) {
        QaParts.Both
    } else {
        QaParts.entries.getOrElse((date.toEpochDay() % DAYS_IN_WEEK).toInt()) { QaParts.Both }
    }

private const val DAYS_IN_WEEK = 7
