// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.MetricChange
import io.github.saltboard.core.metric.ShortNights
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.PeriodBarColors
import io.github.saltboard.core.ui.chart.PeriodBarData
import io.github.saltboard.core.ui.chart.PeriodBarLine
import io.github.saltboard.core.ui.chart.PeriodBars
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.CardChip
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.HeaderDetail
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.WideCardHeader
import io.github.saltboard.core.ui.components.durationText
import io.github.saltboard.core.ui.components.unbroken
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenSentences
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.metricNumber

/**
 * The nights on the purple block (docs/ux-trends.md section 5): the average night with the average
 * score, how many were under seven hours, a line when the last seven nights had several short ones,
 * and a bar per night from zero with the seven-hour line. A night is over once the watch has sent
 * it, so the last one always counts.
 */
@Composable
internal fun SleepCard(
    summary: TrendsSummary,
    modifier: Modifier = Modifier,
    clickable: Boolean = true,
) {
    val sleep = summary.sleep
    val topic = SaltboardTheme.topics.of(Topic.Sleep)
    val tone = topic.block
    val title = stringResource(R.string.today_sleep_title)
    val average = stringResource(R.string.trends_avg_per_night)
    // Whole minutes, so the number, TalkBack and the comparison say the same.
    val seconds = MetricChange.wholeMinutes(sleep.meanDurationSeconds ?: 0.0)
    val score = sleep.meanScore?.let {
        stringResource(R.string.trends_average_score, Format.integer(it))
    }
    val nights = nightLines(sleep)
    val open = LocalOpenMetric.current?.takeIf { clickable }
    val none = if (sleep.hasData) null else noNightsText(summary)
    val spoken = if (none == null) {
        spokenSentences(
            spokenParts(title, average, spokenDuration(seconds), score),
            nights.short,
            nights.last,
            spokenHighLow(summary.days, sleep.durationPerNight) { spokenDuration(it) },
        )
    } else {
        spokenParts(title, none)
    }
    SaltboardCard(
        modifier
            .viewTrendClickable(
                MaterialTheme.shapes.large,
                open?.let { { it(DetailMetric.Sleep) } },
            )
            // After the click, which it would clear: the card is read once, in words.
            .clearAndSetSemantics { contentDescription = spoken },
        tone = tone,
    ) {
        Column(
            Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.s),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            WideCardHeader(
                topic = Topic.Sleep,
                glyph = MetricGlyph.Sleep,
                title = title,
                tone = tone,
                detail = { HeaderDetail(none ?: average) },
            )
            if (none == null) {
                AverageNight(seconds, score)
                StatusLine(nights.short)
                nights.last?.let { StatusLine(it) }
                NightBars(summary)
            }
        }
    }
}

/** "2 of 3 nights under 7 h", and "Last 7 nights: 3 under 7 hours" when that rule speaks. */
private class NightLines(val short: String, val last: String?)

@Composable
private fun nightLines(sleep: SleepStats) = NightLines(
    short = pluralStringResource(
        R.plurals.trends_short_nights,
        sleep.shortNights,
        sleep.shortNights,
        sleep.nights,
        GuideNumbers.sleepHours(),
    ),
    last = sleep.lastNights?.let {
        stringResource(
            R.string.today_insight_r4,
            Format.integer(ShortNights.NIGHTS),
            Format.integer(it),
            GuideNumbers.sleepHours(),
        )
    },
)

/** "per night · no nights synced yet". */
@Composable
private fun noNightsText(summary: TrendsSummary): String = stringResource(
    if (summary.isComplete) {
        R.string.trends_sleep_per_night_none
    } else {
        R.string.trends_sleep_per_night_none_yet
    },
)

/** The average time asleep with the average [score] at the end of its line, or under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AverageNight(seconds: Double, score: String?) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        val style = MaterialTheme.typography.displaySmall.metricNumber()
        AutoSizeNumber(durationText(seconds, style), style = style)
        if (score != null) CardChip(score)
    }
}

@Composable
private fun NightBars(summary: TrendsSummary) {
    val topic = SaltboardTheme.topics.of(Topic.Sleep)
    val hours = stringResource(R.string.trends_sleep_7h, GuideNumbers.sleepHours())
    val data = remember(summary) {
        PeriodBarData(
            values = summary.sleep.durationPerNight,
            labels = xLabels(summary.period, summary.days),
        )
    }
    PeriodBars(
        data,
        PeriodBarColors(
            bar = topic.accent,
            onBar = topic.onAccent,
            ink = topic.block.content,
            quiet = topic.block.secondaryContent,
        ),
        height = NIGHT_BARS_HEIGHT,
        line = PeriodBarLine(TrendMath.SHORT_NIGHT_SECONDS.toDouble(), unbroken(hours)),
    )
}

/** The card while the nights load, in its size. */
@Composable
internal fun SleepCardSkeleton(summary: TrendsSummary, modifier: Modifier = Modifier) {
    CardSkeleton(
        label = loadingText(stringResource(R.string.today_sleep_title)),
        tone = SaltboardTheme.topics.of(Topic.Sleep).block,
        modifier = modifier,
        lines = 3,
    ) {
        SleepCard(remember(summary) { TrendsUsual.sleep(summary) }, clickable = false)
    }
}

private val NIGHT_BARS_HEIGHT = 80.dp
