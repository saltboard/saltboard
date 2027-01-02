// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.HrvStatusMath
import io.github.saltboard.core.metric.MetricChange
import io.github.saltboard.core.metric.SportTotal
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone

/**
 * Usual values in the days of a period, for the size of its loading cards alone: nothing of them is
 * drawn or read ([io.github.saltboard.core.ui.components.CardSkeleton]).
 */
internal object TrendsUsual {
    private const val STEPS = 8_000.0
    private const val SLEEP_SECONDS = 7.2 * 3_600
    private const val SCORE = 80.0
    private const val WEEK_MINUTES = 150.0
    private const val WEEK_VIGOROUS = 30

    /** One [value] on each day of [this] period up to today. */
    private fun TrendsSummary.daily(value: Double): List<Double?> =
        days.map { day -> value.takeIf { !day.isAfter(today) } }

    private fun TrendsSummary.headline(value: Double) =
        Headline(value, days = 1, soFar = comparedDays == null)

    fun steps(summary: TrendsSummary): TrendsSummary {
        val compared = summary.comparedDays
        val days = compared?.dayCount ?: 0
        return summary.copy(
            steps = StepsStats(
                perDay = summary.daily(STEPS),
                headline = summary.headline(STEPS),
                total = STEPS * maxOf(days, 1),
                todayInTotal = !summary.isComplete,
                goals = summary.days.map { STEPS + 1 },
                daysAtGoal = 0,
                goalDays = days,
                todayAtGoal = false,
                change = compared?.let {
                    MetricChange.of(DetailMetric.Steps, STEPS, STEPS / 1.34)
                },
                changeDays = compared?.let { ComparedDays(it) },
            ),
            failed = FailedParts(emptyList()),
        )
    }

    fun tiles(summary: TrendsSummary): TrendsSummary = summary.copy(
        distance = SumStats(summary.daily(6_000.0), 42_000.0, summary.headline(6_000.0)),
        activeKcal = SumStats(summary.daily(500.0), 3_500.0, summary.headline(500.0)),
        intensity = IntensityStats(
            summary.daily(20.0),
            WEEK_MINUTES - 1,
            Headline(WEEK_MINUTES - 1, days = 1, soFar = false),
            WEEK_MINUTES.toInt(),
            WEEK_VIGOROUS,
        ),
        activities = ActivityStats(
            count = 3,
            totalSeconds = 9_000.0,
            byType = listOf(
                SportTotal(ActivityGroup.Run, 2, 5_400.0),
                SportTotal(ActivityGroup.Swim, 1, 3_600.0),
            ),
            secondsPerDay = summary.daily(3_600.0),
            activeDays = emptySet(),
        ),
        failed = FailedParts(emptyList()),
    )

    fun sleep(summary: TrendsSummary): TrendsSummary = summary.copy(
        sleep = SleepStats(
            durationPerNight = summary.daily(SLEEP_SECONDS),
            meanDurationSeconds = SLEEP_SECONDS,
            meanScore = SCORE,
            shortNights = 1,
            nights = if (summary.comparedDays == null) 1 else 3,
        ),
    )

    fun recovery(summary: TrendsSummary): TrendsSummary {
        fun series(value: Double) = MeanSeries(
            summary.daily(value),
            summary.headline(value),
            usual = value,
            againstUsual = Direction.Same.takeIf { summary.comparedDays != null },
        )
        return summary.copy(
            restingHr = series(50.0),
            stress = series(30.0),
            hrv = HrvStats(summary.daily(50.0), 50.0, 50, HrvStatusMath.BALANCED, null),
            bodyBattery = BodyBatteryStats(series(80.0), summary.headline(20.0)),
            failed = FailedParts(emptyList()),
        )
    }

    /** Three rows, as the card has when much has changed. */
    fun changes(summary: TrendsSummary): PeriodChanges? = summary.comparedDays?.let { completed ->
        val days = ComparedDays(completed)
        val change = Change(-12.0, Direction.Down, Tone.Neutral, isPercent = true)
        PeriodChanges(
            listOf(
                ComparedRow(ComparedKind.Steps, STEPS, STEPS, change, days),
                ComparedRow(ComparedKind.Sleep, SLEEP_SECONDS, SLEEP_SECONDS, change, days),
                ComparedRow(ComparedKind.Stress, 30.0, 30.0, change, days),
            ),
            days,
        )
    }
}
