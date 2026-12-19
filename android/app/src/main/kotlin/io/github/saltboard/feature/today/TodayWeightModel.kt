// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.repository.LatestWeighIn
import io.github.saltboard.data.repository.Part
import java.time.LocalDate

/*
 * The Weight card's model: extensions of [TodayModelBuilder], whose `build` calls them with the
 * rest of the day.
 */

/**
 * The Weight card of [date] from its [part]: the latest weigh-in on or before the day, its own
 * or, without one, the latest earlier one the same request names (Garmin's
 * `previousDateWeight`, about 31 days before the day's 28-day bucket), else the one the
 * backwards [search] found ([io.github.saltboard.data.repository.WeighInSearch], up to five
 * years back). Hidden when the search found none or has not answered (the card appears when
 * it does); a failed search with nothing found shows Retry.
 */
fun TodayModelBuilder.weight(
    part: Part<WeightHistory>?,
    search: Part<WeightEntry?>?,
    date: LocalDate,
): Section<WeightModel> = when (part) {
    null -> Section.Loading

    is Part.Failed -> Section.Failed(part.error)

    is Part.Loaded -> {
        val found = weightModel(part.value, date)
            ?: search?.valueOrNull?.let { weightModel(WeightHistory(emptyList(), it), date) }
        when {
            found != null -> Section.Shown(found)
            search is Part.Failed -> Section.Failed(search.error)
            else -> Section.Hidden
        }
    }
}

/** The card's weigh-in of [date] from [history]; null without one ([LatestWeighIn]). */
fun TodayModelBuilder.weightModel(history: WeightHistory, date: LocalDate): WeightModel? {
    val latest = LatestWeighIn.of(history, date) ?: return null
    val day = checkNotNull(latest.localDate)
    val onDay = history.entries.count { LatestWeighIn.isReal(it) && it.localDate == day }
    val time = latest.localDateTime?.toLocalTime()?.minuteOnly()
    return WeightModel(
        kg = checkNotNull(latest.weightKg),
        bodyFatPercent = latest.bodyFat?.takeIf { it > 0 },
        bmi = latest.bmi?.takeIf { it > 0 },
        date = day,
        time = time?.takeIf { day == date && onDay >= 2 },
        earlier = day.isBefore(date),
        outOfDate = WeighInAge.isOutOfDate(day, date),
    )
}
