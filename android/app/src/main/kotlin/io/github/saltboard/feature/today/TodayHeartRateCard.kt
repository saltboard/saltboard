// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.ChartReferenceLine
import io.github.saltboard.core.ui.chart.CurveSpan
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.curveTicks
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.HeaderDetail
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.WideCardHeader
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.spokenBpm
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic

/**
 * The heart rate of the day (docs/ux-home.md section 5.7): the last value with its time while the
 * day runs, the lowest and the highest, and the course over 24 hours on a bpm scale with the resting
 * heart rate as a dashed line. TalkBack reads all of it as the chart's text and can step through the
 * chart's points.
 *
 * @param onOpen null = not tappable (the shape of the loading card).
 */
@Composable
internal fun HeartRateCard(
    hr: HeartRateModel,
    isToday: Boolean,
    onOpen: ((DetailMetric) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.today_hr_title)
    val tone = SaltboardTheme.topics.neutral
    val is24Hour = is24HourClock()
    val time = Format.hourOfDay(hr.hours.last(), is24Hour)
    val last = hr.bpm.last()
    val latest = if (isToday) {
        stringResource(R.string.today_hr_latest, Bidi.inSentence(Format.bpm(last)), time)
    } else {
        null
    }
    val range =
        stringResource(R.string.today_hr_a11y, Format.integer(hr.min), Format.integer(hr.max))
    val spoken = spokenParts(
        range,
        latest?.let { stringResource(R.string.today_hr_latest, spokenBpm(last), time) },
    )
    val extremes = remember(hr) {
        hr.bpm + listOfNotNull(hr.min, hr.max, hr.resting).map { it.toDouble() }
    }
    SaltboardCard(
        modifier.viewTrendClickable(
            MaterialTheme.shapes.large,
            onOpen?.let { open -> { open(DetailMetric.HeartRate) } },
        ),
    ) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            WideCardHeader(
                topic = Topic.Heart,
                glyph = MetricGlyph.HeartRate,
                title = title,
                tone = tone,
                // The visible "bpm" is never read: the chart's text says it in words.
                modifier = Modifier.clearAndSetSemantics { contentDescription = title },
                detail = { HeartRateFacts(latest, hr) },
            )
            SaltboardLineChart(
                x = hr.hours,
                y = hr.bpm,
                color = SaltboardTheme.topics.of(Topic.Heart).series,
                areaFill = true,
                xRange = 0.0..24.0,
                // Garmin takes the extremes from finer data than these samples, so they can lie
                // outside the curve: the axis holds every number the card names.
                yTicks = curveTicks(extremes.min(), extremes.max(), CurveSpan.HeartRate),
                xLabels = listOf(0, 6, 12, 18).map {
                    ChartLabel(it.toDouble(), Format.axisHour(it, is24Hour))
                },
                gapThreshold = TodayModelBuilder.HR_GAP_HOURS,
                referenceLines =
                    listOfNotNull(hr.resting?.let { ChartReferenceLine(it.toDouble()) }),
                tooltip = { i ->
                    val value = Bidi.inSentence(Format.bpm(hr.bpm[i]))
                    "$value · ${Format.hourOfDay(hr.hours[i], is24Hour)}"
                },
                contentDescription = spoken,
                lastDot = if (isToday) tone.content else Color.Unspecified,
            )
        }
    }
}

/** The [latest] value, "Min 50" and "Max 150", on one line while they fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeartRateFacts(latest: String?, hr: HeartRateModel) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s)) {
        if (latest != null) HeaderDetail(latest)
        hr.min?.let {
            HeaderDetail("${stringResource(R.string.today_hr_min)} ${Format.integer(it)}")
        }
        hr.max?.let {
            HeaderDetail("${stringResource(R.string.today_hr_max)} ${Format.integer(it)}")
        }
    }
}

/** The card while its parts load, in its size. */
@Composable
internal fun HeartRateSkeleton(isToday: Boolean, modifier: Modifier = Modifier) {
    CardSkeleton(
        label = loadingText(stringResource(R.string.today_hr_title)),
        tone = SaltboardTheme.topics.neutral,
        modifier = modifier,
        lines = 3,
    ) {
        HeartRateCard(UsualHeartRate, isToday, onOpen = null)
    }
}

/** Usual values, for the size of the loading card. */
private val UsualHeartRate = HeartRateModel(
    hours = listOf(0.0, 12.0),
    bpm = listOf(50.0, 80.0),
    min = 50,
    max = 150,
    resting = 50,
)
