// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ChangeRow
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.HrvStatusMath
import io.github.saltboard.core.metric.HrvStatusShare
import io.github.saltboard.core.metric.Vo2Estimate
import io.github.saltboard.core.metric.Vo2Medians
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.metric.Vo2Year
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.PastSport
import java.time.LocalDate

/** Synthetic values for the cards of Me. */
internal object MeSamples {
    val today: LocalDate = LocalDate.of(2026, 12, 21)

    private val estimates = (0L..1_600L step 40).map {
        Vo2Estimate(today.minusDays(1_600 - it), 44.3 + it / 432.0, 48, Vo2Sport.Running)
    }

    private val years = listOf(
        44.3 to 2022,
        45.1 to 2023,
        46.4 to 2024,
        45.9 to 2025,
        48.0 to 2026,
    ).map { (median, year) ->
        val days = estimates.map { it.date }.filter { it.year == year }
        Vo2Year(median, days.first(), days.last(), days.distinctBy { it.month }.size)
    }

    /** Five years, with both changes. */
    val sixYears = Vo2Hero(
        latest = estimates.last(),
        stale = false,
        recent = Vo2Medians(47.4, 46.2, Change(1.2, Direction.Up, Tone.Good)),
        history = Vo2Years(
            DateRange(estimates.first().date, today),
            estimates,
            years,
            Vo2Trend.yearsChange(years),
            hasEarlier = true,
        ),
    )

    /** The usual account: the three years that are read by themselves, with both changes. */
    val threeYears = years.takeLast(3).let { last ->
        val history = sixYears.history!!.copy(years = last, change = Vo2Trend.yearsChange(last))
        sixYears.copy(history = history)
    }

    /** The last estimate, of a ride, is nine months old. */
    val stale = Vo2Hero(
        latest = Vo2Estimate(LocalDate.of(2025, 9, 28), 52.6, 53, Vo2Sport.Cycling),
        stale = true,
        recent = null,
        history = null,
    )

    fun average(mean: Double, vararg last: Double) = DailyAverage(
        mean,
        DateRange.lastDays(today.minusDays(1), 28),
        List(28 - last.size) { mean } + last.toList(),
    )

    val learning = Learning(
        usual = Progress(9, 14),
        hrvStatus = Progress(9, 21),
        vo2Max = true,
        fitnessAge = true,
    )

    private fun row(
        metric: DetailMetric,
        recent: Double,
        before: Double,
        percent: Boolean = false,
    ) = ChangeRow(
        metric,
        recent,
        before,
        TrendMath.change(
            recent,
            before,
            if (metric == DetailMetric.Sleep) 1_200.0 else metric.threshold,
            Polarity.Neutral,
            percent,
        )!!,
    )

    /** Every group, with a difference in every unit. */
    val changes = MeChanges(
        groups = mapOf(
            ChangeGroup.Improving to listOf(
                ChangeRow(DetailMetric.Vo2Max, 47.4, 46.2, sixYears.recent!!.change),
                row(DetailMetric.Intensity, 143.0, 119.0, percent = true),
            ),
            ChangeGroup.Higher to listOf(row(DetailMetric.Steps, 10_180.0, 8_950.0, true)),
            ChangeGroup.Lower to listOf(row(DetailMetric.Sleep, 24_480.0, 25_800.0)),
            ChangeGroup.Steady to listOf(row(DetailMetric.HeartRate, 53.0, 55.0)),
        ),
        hrv = HrvStatusShare(HrvStatusMath.BALANCED, 23, 28),
        partial = false,
    )

    val belowReference = listOf(
        BelowReference(DetailMetric.Intensity, 119.0),
        BelowReference(DetailMetric.Sleep, 24_480.0),
    )

    private val november = LocalDate.of(2026, 11, 1)

    /** 36 months of every metric up to November, whose value is [last] for each of them. */
    fun monthsEndingWith(last: Double) = OwnMonths(
        MonthMetric.entries.map { metric ->
            val before = List(35) { i ->
                // 26 of them below 9,803, in no order.
                val rank = (i * 11) % 35
                MonthDot(
                    november.minusMonths(35L - i),
                    if (rank < 26) 7_000.0 + rank * 100 else 9_900.0 + (rank - 26) * 150,
                )
            }
            MonthSeries(metric, before + MonthDot(november, last))
        },
    )

    val months = monthsEndingWith(9_803.0)

    /** Every sport by name, over for a while. */
    val pastSports = ActivityGroup.entries.filter { it != ActivityGroup.Other }
        .mapIndexed { i, sport -> PastSport(sport, LocalDate.of(2025, 9 - i, 14)) }
}
