// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.HistoryChart
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.PagedScrollMemory
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.RelativeDay
import io.github.saltboard.core.ui.TrackPosition
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.art.glyph
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.SaltboardColumnChart
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.SaltboardRangeBarChart
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.chart.describeUsualRange
import io.github.saltboard.core.ui.components.AddWeighInHint
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.LastWeighInLine
import io.github.saltboard.core.ui.components.PeriodBarLabels
import io.github.saltboard.core.ui.components.PeriodBarState
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardDatePickerDialog
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.components.SaltboardPeriodPager
import io.github.saltboard.core.ui.components.SaltboardPeriodTopBar
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SaltboardShape
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.rememberPageListState
import io.github.saltboard.core.ui.rememberPagedScrollMemory
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import io.github.saltboard.core.ui.unitWord
import io.github.saltboard.data.error.GarminException
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.floor

/**
 * Data color of [metric]: the fixed series tokens, never dynamic secondary/tertiary, matching the Today
 * rings (intensity amber, Body Battery blue, everything else the brand teal).
 */
@Composable
internal fun seriesColor(metric: DetailMetric): Color = when (metric) {
    DetailMetric.Intensity -> SaltboardTheme.colors.seriesIntensity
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
                    val xMin = if (chart.fullDay) 0.0 else floor(chart.hours.first())
                    val xMax = if (chart.fullDay) 24.0 else kotlin.math.ceil(chart.hours.last())
                    val step = if (chart.fullDay) 6 else 2
                    val labels = (xMin.toInt()..xMax.toInt() step step).map { h ->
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
                        xRange = xMin..xMax,
                        xLabels = labels,
                        unit = unit,
                        gapThreshold = if (metric == DetailMetric.HeartRate) 0.25 else null,
                        tooltip = { i ->
                            "${formatValue(
                                metric,
                                chart.values[i],
                            )} $unit · ${Format.hourOfDay(
                                chart.hours[i],
                                is24Hour,
                            )}".replace("  ", " ")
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
                            chart.deep,
                            SaltboardTheme.colors.seriesSteps,
                        ),
                        Triple(
                            R.string.metric_stage_light,
                            chart.light,
                            lerp(SaltboardTheme.colors.seriesSteps, c.surface, 0.6f),
                        ),
                        Triple(
                            R.string.metric_stage_rem,
                            chart.rem,
                            lerp(SaltboardTheme.colors.seriesSteps, c.surface, 0.35f),
                        ),
                        Triple(
                            R.string.metric_stage_awake,
                            chart.awake,
                            SaltboardTheme.colors.seriesBattery,
                        ),
                    )
                    val legend = segments.map { (name, seconds, _) ->
                        "${stringResource(name)} ${Format.duration(seconds)}"
                    }.joinToString(" · ")
                    SaltboardStackedBar(
                        segments.map {
                            SaltboardStackSegment(it.second.toDouble(), it.third)
                        },
                        height = 16.dp,
                        contentDescription = legend,
                    )
                    Text(
                        legend,
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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

// ---------------------------------------------------------------- range + history
