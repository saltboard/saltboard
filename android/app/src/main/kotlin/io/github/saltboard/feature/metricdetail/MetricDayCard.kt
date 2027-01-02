// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.chart.roundTicks
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.formatValue
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.core.ui.unitOf

/**
 * Data color of [metric]: the fixed series tokens, never dynamic secondary/tertiary (Body Battery
 * blue, everything else the brand teal). A metric of two parts has the colours of Today's cards:
 * the active calories, also alone, and the moderate minutes, which stand at the bottom of a bar.
 */
@Composable
internal fun seriesColor(metric: DetailMetric): Color = when (metric) {
    DetailMetric.Calories -> SaltboardTheme.topics.of(Topic.Activity).accent
    DetailMetric.Intensity -> SaltboardTheme.topics.data.intensityModerate
    DetailMetric.BodyBattery -> SaltboardTheme.colors.seriesBattery
    else -> SaltboardTheme.colors.seriesSteps
}

@Composable
internal fun DayCard(metric: DetailMetric, chart: DayChart) {
    val unit = unitOf(metric).orEmpty()
    val is24Hour = is24HourClock()
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Text(
                stringResource(R.string.metric_day_title),
                style = MaterialTheme.typography.titleMedium,
            )
            when (chart) {
                is DayChart.Line -> {
                    val labels = chart.labelledHours.map { h ->
                        ChartLabel(h.toDouble(), Format.axisHour(h, is24Hour))
                    }
                    SaltboardLineChart(
                        x = chart.hours,
                        y = chart.values,
                        height = SaltboardSizes.chartOnDetail,
                        color = seriesColor(metric),
                        areaFill = chart.areaFill,
                        stepped = chart.stepped,
                        showPoints = chart.points,
                        xRange = chart.axis.first.toDouble()..chart.axis.last.toDouble(),
                        xLabels = labels,
                        unit = unit,
                        gapThreshold = if (metric == DetailMetric.HeartRate) 0.25 else null,
                        yTicks = roundTicks(chart.values.min(), chart.values.max()),
                        tooltip = { i ->
                            val value = "${formatValue(metric, chart.values[i])} $unit".trim()
                            val time = Format.hourOfDay(chart.hours[i], is24Hour)
                            "${Bidi.inSentence(value)} · $time"
                        },
                        contentDescription = stringResource(
                            R.string.metric_day_desc,
                            stringResource(metric.titleRes()),
                            formatValue(metric, chart.values.min()),
                            formatValue(metric, chart.values.max()),
                        ),
                    )
                    chart.events.forEach { e ->
                        Text(
                            "${e.time?.let {
                                Format.timeOfDay(it, is24Hour)
                            } ?: ""}  ${eventName(e.type)} ${eventImpactText(e.impact)}".trim(),
                            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        )
                    }
                }

                is DayChart.StressSplit -> {
                    val c = MaterialTheme.colorScheme
                    val base = SaltboardTheme.colors.seriesSteps
                    val tones =
                        listOf(
                            lerp(base, c.surface, 0.7f),
                            lerp(base, c.surface, 0.5f),
                            lerp(base, c.surface, 0.25f),
                            base,
                        )
                    val values = listOf(chart.rest, chart.low, chart.medium, chart.high)
                    val names = listOf(
                        R.string.trends_stress_rest,
                        R.string.trends_stress_low,
                        R.string.trends_stress_medium,
                        R.string.trends_stress_high,
                    ).map {
                        stringResource(it)
                    }
                    val legend = names.zip(values).joinToString(" · ") { (n, v) ->
                        "$n ${Format.integer(v)}%"
                    }
                    SaltboardStackedBar(
                        values.zip(tones).map { (v, t) ->
                            SaltboardStackSegment(v, t)
                        },
                        height = 16.dp,
                        contentDescription = legend,
                    )
                    Text(
                        legend,
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is DayChart.SleepNight -> {
                    val c = MaterialTheme.colorScheme
                    val segments = listOf(
                        Triple(
                            R.string.metric_stage_deep,
                            chart.minutes.deep,
                            SaltboardTheme.colors.seriesSteps,
                        ),
                        Triple(
                            R.string.metric_stage_light,
                            chart.minutes.light,
                            lerp(SaltboardTheme.colors.seriesSteps, c.surface, 0.6f),
                        ),
                        Triple(
                            R.string.metric_stage_rem,
                            chart.minutes.rem,
                            lerp(SaltboardTheme.colors.seriesSteps, c.surface, 0.35f),
                        ),
                        Triple(
                            R.string.metric_stage_awake,
                            chart.minutes.awake,
                            SaltboardTheme.colors.seriesBattery,
                        ),
                    )
                    val stages = segments.map { (name, minutes, _) ->
                        stringResource(name) to minutes * SECONDS_PER_MINUTE
                    }
                    // In words, once: the bar says nothing that the line under it does not.
                    val spoken = spokenList(
                        stages.map { (name, seconds) -> "$name ${spokenDuration(seconds)}" },
                    )
                    Column(
                        Modifier.clearAndSetSemantics { contentDescription = spoken },
                        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
                    ) {
                        SaltboardStackedBar(
                            segments.map {
                                SaltboardStackSegment(it.second.toDouble(), it.third)
                            },
                            height = 16.dp,
                        )
                        Text(
                            stages.joinToString(" · ") { (name, seconds) ->
                                "$name ${Bidi.inSentence(Format.duration(seconds))}"
                            },
                            style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (chart.bedtime != null && chart.wake != null) {
                        Text(
                            stringResource(
                                R.string.metric_bed_wake,
                                Format.timeOfDay(chart.bedtime, is24Hour),
                                Format.timeOfDay(chart.wake, is24Hour),
                            ),
                            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun eventName(type: String): String = when (type.uppercase()) {
    "SLEEP" -> stringResource(R.string.metric_event_sleep)
    "RECOVERY" -> stringResource(R.string.metric_event_rest)
    "ACTIVITY" -> stringResource(R.string.metric_event_activity)
    "NAP" -> stringResource(R.string.metric_event_nap)
    else -> stringResource(R.string.metric_event_other)
}

private const val SECONDS_PER_MINUTE = 60.0

// ---------------------------------------------------------------- range + history
