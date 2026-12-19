// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryV2
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.IntensityMinutesV2
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.repository.Part
import java.time.LocalDate

/** Synthetic days, periods and summaries of [TrendsAggregationTest] and [TrendsMetricStatsTest]. */
internal object TrendsAggregationFixtures {
    fun d(s: String) = LocalDate.parse(s)

    fun day(
        date: String,
        steps: Double? = null,
        distance: Double? = null,
        rhr: Int? = null,
        moderate: Int? = null,
        vigorous: Int? = null,
        bbHigh: Int? = null,
        bbLow: Int? = null,
    ) = DailySummaryV2(
        calendarDate = date,
        movement = MovementV2(
            steps = GoalValueV2(value = steps, goal = 10_000.0, distanceInMeters = distance),
        ),
        heartRate = HeartRateV2(restingValue = rhr),
        intensityMinutes = if (moderate == null &&
            vigorous == null
        ) {
            null
        } else {
            IntensityMinutesV2(goal = 150, moderate = moderate, vigorous = vigorous)
        },
        bodyBattery = BodyBatteryV2(maxValue = bbHigh, minValue = bbLow),
    )

    fun snapshot(
        range: DateRange,
        days: List<DailySummaryV2> = emptyList(),
        sleep: List<DailySleep> = emptyList(),
        hrv: List<HrvSummary> = emptyList(),
        activities: List<ActivityListItem> = emptyList(),
        maxMet: List<MaxMetDay> = emptyList(),
        weights: List<WeightEntry> = emptyList(),
        before: WeightEntry? = null,
    ) = PeriodParts(
        range = range,
        days = Part.Loaded(days),
        sleep = Part.Loaded(sleep),
        hrv = Part.Loaded(hrv),
        activities = Part.Loaded(activities),
        maxMetrics = Part.Loaded(maxMet),
        weight = Part.Loaded(WeightHistory(weights, before)),
    )

    val unavailable = Part.Failed(GarminException.Network(java.io.IOException("none")))

    /** A period whose parts all failed: nothing to compare with. */
    fun unavailable(range: DateRange) = PeriodParts(
        range,
        unavailable,
        unavailable,
        unavailable,
        unavailable,
        unavailable,
        unavailable,
    )

    /**
     * The summary of a page whose parts have all arrived; a null [previous] or [baselineDays] did
     * not load.
     */
    fun summarize(
        period: TrendsPeriod,
        current: PeriodParts,
        previous: PeriodParts?,
        baselineDays: List<DailySummaryV2>?,
        today: LocalDate,
    ) = TrendsAggregator.summarize(
        period,
        TrendsParts(
            current = current,
            previous = previous ?: unavailable(period.previous(current.range)),
            baseline = baselineDays?.let { Part.Loaded(it) } ?: unavailable,
            fitnessAge = Part.Loaded(null),
        ),
        today,
    )

    val week = DateRange.isoWeek(d("2026-11-23")) // Mon 23 .. Sun 29 Nov

    val prevWeek = DateRange.isoWeek(d("2026-11-16"))

    val afterWeek = d("2026-12-03")
}
