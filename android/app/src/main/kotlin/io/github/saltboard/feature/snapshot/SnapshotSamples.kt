// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import io.github.saltboard.core.metric.UsualSleepTimes
import io.github.saltboard.core.metric.Vo2Step
import io.github.saltboard.core.time.SnapshotWindow
import java.time.LocalDate
import java.time.LocalTime

/**
 * The usual Snapshot cards, with synthetic values of usual length, that the skeletons lay out
 * without drawing them (docs/ux-snapshot-tab.md §1.5): each skeleton is its real card with these
 * values, so it has the card's lines, wraps at the same width and grows with the font like it.
 *
 * - Fitness: VO2max with its last change, last estimate and chart, beside the fitness age.
 * - Sleep: a full window (average, direction, long nights, score, usual times, chart).
 * - Recovery: resting HR with a direction and its start, beside HRV with its status.
 * - Weight: out of date with body fat and the hint (the tallest without a chart).
 */
internal object SnapshotSamples {
    /** A 12-point chart ending in the month of [today]. */
    private fun chart(window: SnapshotWindow, today: LocalDate): ChartSeries {
        val start = window.chartStart(today)
        val points = (0L until SnapshotWindow.CHART_POINTS.toLong()).map { i ->
            val date = when (window) {
                SnapshotWindow.WEEKS -> start.plusWeeks(i)
                SnapshotWindow.MONTHS -> start.plusMonths(i)
            }
            ChartPoint(date, SAMPLE_VALUE + i % 3)
        }
        return ChartSeries(points, band = (SAMPLE_VALUE - 1)..(SAMPLE_VALUE + 1))
    }

    fun fitness(window: SnapshotWindow, today: LocalDate) = FitnessRow(
        vo2 = Vo2MaxTile(
            latest = 48,
            latestDate = today.minusDays(3),
            fromRun = true,
            step = Vo2Step(47, 48, today.minusDays(20)),
            unchangedSince = null,
            stale = false,
            direction = null,
            directionSince = today.minusDays(window.baselineDays.toLong()),
            chart = chart(window, today),
        ),
        vo2Never = false,
        fitnessAge = FitnessAgeTile(
            age = 35,
            startAge = 36,
            startDate = today.minusDays(window.baselineDays.toLong()),
            actualAge = 41,
        ),
    )

    fun sleep(window: SnapshotWindow, today: LocalDate) = SleepCard(
        validity = Validity(window.recentDays, window.recentMinDays, ValidityState.OK),
        meanSeconds = 7 * 3600.0 + 25 * 60,
        direction = Direction(DirectionKind.UP, 25 * 60.0),
        nights = window.recentDays,
        longNights = window.recentDays / 2,
        scoreMean = 80.0,
        scoreDirection = Direction(DirectionKind.SAME, 1.0),
        timing = UsualSleepTimes(LocalTime.of(23, 10), LocalTime.of(6, 40), 20),
        hotSeasonNote = false,
        chart = chart(window, today),
    )

    fun recovery(window: SnapshotWindow, today: LocalDate) = RecoveryRow(
        restingHr = RestingHrTile(
            validity = Validity(window.recentDays, window.recentMinDays, ValidityState.OK),
            meanBpm = 52.0,
            direction = Direction(DirectionKind.UP, 4.0, today.minusDays(9)),
            hotSeasonNote = false,
            chart = chart(window, today),
        ),
        hrv = HrvTile(
            weeklyAvg = 50,
            status = "BALANCED",
            statusSince = today.minusDays(40),
            statusDays = window.recentDays - 2,
            windowDays = window.recentDays,
            chart = chart(window, today),
        ),
    )

    fun weight(today: LocalDate) = WeightCard(
        latest = WeighIn(today.minusDays(40), 80.4),
        bodyFatPercent = 25.1,
        state = WeightState.OutOfDate,
        points = emptyList(),
    )

    /** Every card loading: the model the screen-wide skeleton draws before any card has data. */
    fun loading(window: SnapshotWindow, showWeight: Boolean) = SnapshotModel(
        window = window,
        fitness = CardLoad.Loading,
        sleep = CardLoad.Loading,
        recovery = CardLoad.Loading,
        weight = if (showWeight) {
            WeightCard(null, null, WeightState.Loading, emptyList())
        } else {
            null
        },
        hotSeason = false,
        chartSpan = if (window == SnapshotWindow.WEEKS) ChartSpan.WEEKS_12 else ChartSpan.MONTHS_12,
    )

    private const val SAMPLE_VALUE = 50.0
}
