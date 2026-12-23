// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.UsualSleepTimes
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.chart.TrendBarChart
import io.github.saltboard.core.ui.components.durationText
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme

// ---------------------------------------------------------------- sleep

@Composable
internal fun SleepCard(summary: TrendsSummary) {
    val sleep = summary.sleep
    if (!sleep.hasData) return
    // Fixed data-series color, never the dynamic primary.
    val primary = SaltboardTheme.colors.seriesSteps
    val colors = sleep.qualifierPerNight.map { q ->
        // Bars colored by Garmin's score qualifier (product.md "bar per night colored by score").
        when (q?.uppercase()) {
            "EXCELLENT" -> primary
            "GOOD" -> primary.copy(alpha = 0.75f)
            "FAIR" -> primary.copy(alpha = 0.5f)
            "POOR" -> primary.copy(alpha = 0.3f)
            else -> MaterialTheme.colorScheme.outline
        }
    }
    val hours = sleep.durationPerNight.map { it?.div(3600.0) }
    val metric = stringResource(R.string.trends_sleep_title)
    TrendCard(
        title = metric,
        trailing = pluralText(
            R.plurals.trends_short_nights,
            sleep.shortNights,
            sleep.shortNights,
            sleep.nights,
            GuideNumbers.sleepHours(),
        ),
        metric = DetailMetric.Sleep,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.l)) {
            val meanSeconds = sleep.meanDurationSeconds
            if (meanSeconds != null) {
                HeroValue(
                    durationText(meanSeconds, heroStyle()),
                    label = withCoverage(
                        stringResource(R.string.trends_avg_per_night),
                        summary.coverage(sleep.durationPerNight),
                        nights = true,
                    ),
                )
            } else {
                HeroValue(
                    Format.duration(null),
                    unit = null,
                    label = stringResource(R.string.trends_avg_per_night),
                )
            }
            if (sleep.meanScore != null) {
                HeroValue(
                    Format.integer(sleep.meanScore),
                    unit = null,
                    label = stringResource(R.string.trends_avg_sleep_score),
                )
            }
        }
        SleepChangeLines(summary)
        UsualTimesLine(sleep.usualTimes)
        TrendBarChart(
            values = hours,
            xLabels = xLabels(summary.period, summary.days),
            description = seriesDescription(
                metric,
                summary,
                sleep.durationPerNight,
                nights = true,
            ) {
                Format.duration(it)
            },
            tooltip = { i ->
                sleep.durationPerNight[i]?.let { seconds ->
                    val score = sleep.scorePerNight[i]?.let { " · ${Format.integer(it)}" }.orEmpty()
                    "${dayLabel(summary.days[i])} · ${Format.duration(seconds)}$score"
                }
            },
            formatTick = { Format.hours(it) },
            barColors = colors,
            futureFrom = summary.futureFrom,
            goal = TrendMath.SHORT_NIGHT_SECONDS / 3600.0,
            goalLabel = stringResource(R.string.trends_sleep_7h, GuideNumbers.sleepHours()),
        )
        Text(
            TrendsLegend.Sleep.text(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The Sleep card's comparison with the previous period: the duration change, the score change
 * when the period has a score, and the hot-season note under them.
 */
@Composable
private fun SleepChangeLines(summary: TrendsSummary) {
    val sleep = summary.sleep
    ChangeLine(
        sleep.durationChange,
        summary.previousReference(),
        pending = sleep.changePending,
        formatDelta = ::signedDuration,
    )
    // The score line waits for the comparison period only when the period has a score.
    if (sleep.scoreChange != null || (sleep.changePending && sleep.meanScore != null)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.metric_sleep_score),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (sleep.scoreChange != null) {
                ChangeLine(sleep.scoreChange, summary.previousReference())
            } else {
                ChangeLinePlaceholder(
                    summary.previousReference(),
                    sample = signedInt(SAMPLE_SCORE_POINTS),
                )
            }
        }
    }
    if (summary.hotSeasonNote) HotSeasonNote(R.string.trends_sleep_hot_season)
}

/**
 * "Usually 23:20–07:05 · varies by about 40 min" (docs/health.md §2, sleep timing), or only
 * "Usually 23:20–07:05" when the variation rounds to 0 min; nothing without [times] (too few
 * nights).
 */
@Composable
internal fun UsualTimesLine(times: UsualSleepTimes?) {
    if (times == null) return
    val is24Hour = is24HourClock()
    val window = Format.timeWindow(times.start, times.end, is24Hour)
    val start = Format.timeOfDay(times.start, is24Hour)
    val end = Format.timeOfDay(times.end, is24Hour)
    if (times.variationMinutes == 0) {
        SummaryLine(
            stringResource(R.string.trends_sleep_usual_times_steady, window),
            spoken = stringResource(R.string.trends_sleep_usual_times_steady_spoken, start, end),
        )
    } else {
        SummaryLine(
            stringResource(
                R.string.trends_sleep_usual_times,
                window,
                Format.duration(times.variationMinutes * 60),
            ),
            spoken = stringResource(
                R.string.trends_sleep_usual_times_spoken,
                start,
                end,
                spokenDuration(times.variationMinutes * 60.0),
            ),
        )
    }
}
