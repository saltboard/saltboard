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
 * What the metric is, Garmin's sleep-need explanation (sleep; the adjustment notes are on the
 * Sleep coach card) and the footer.
 */
@Composable
internal fun AboutCard(metric: DetailMetric) {
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.metric_about_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(metric.aboutRes()), style = MaterialTheme.typography.bodyMedium)
            if (metric == DetailMetric.Sleep) {
                Text(
                    stringResource(R.string.metric_about_sleep_need),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (metric == DetailMetric.Weight) {
                Text(
                    stringResource(R.string.composition_about),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                stringResource(R.string.trends_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun OfflineBanner() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(SaltboardSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Icon(
            Icons.Filled.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.error_offline), style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------------------------------------------------------------- per-metric text

@StringRes
internal fun DetailMetric.titleRes(): Int = when (this) {
    DetailMetric.HeartRate -> R.string.metric_title_heart_rate
    DetailMetric.Hrv -> R.string.metric_title_hrv
    DetailMetric.BodyBattery -> R.string.metric_body_battery
    DetailMetric.Stress -> R.string.metric_stress
    DetailMetric.Spo2 -> R.string.metric_title_spo2
    DetailMetric.Sleep -> R.string.trends_sleep_title
    DetailMetric.Steps -> R.string.metric_steps
    DetailMetric.Intensity -> R.string.metric_intensity_minutes
    DetailMetric.ActiveKcal -> R.string.metric_active_kcal
    DetailMetric.Distance -> R.string.metric_distance
    DetailMetric.Weight -> R.string.trends_weight_title
    DetailMetric.Vo2Max -> R.string.fitness_vo2max
    DetailMetric.FitnessAge -> R.string.fitness_age
}

@StringRes
private fun DetailMetric.aboutRes(): Int = when (this) {
    DetailMetric.HeartRate -> R.string.metric_about_heart_rate
    DetailMetric.Hrv -> R.string.metric_about_hrv
    DetailMetric.BodyBattery -> R.string.metric_about_body_battery
    DetailMetric.Stress -> R.string.metric_about_stress
    DetailMetric.Spo2 -> R.string.metric_about_spo2
    DetailMetric.Sleep -> R.string.metric_about_sleep
    DetailMetric.Steps -> R.string.metric_about_steps
    DetailMetric.Intensity -> R.string.metric_about_intensity
    DetailMetric.ActiveKcal -> R.string.metric_about_active_kcal
    DetailMetric.Distance -> R.string.metric_about_distance
    DetailMetric.Weight -> R.string.metric_about_weight
    DetailMetric.Vo2Max -> R.string.fitness_about_vo2
    DetailMetric.FitnessAge -> R.string.fitness_about_age
}

@Composable
internal fun unitOf(metric: DetailMetric): String? = when (metric) {
    DetailMetric.HeartRate -> stringResource(R.string.unit_bpm)
    DetailMetric.Hrv -> stringResource(R.string.unit_ms)
    DetailMetric.Spo2 -> "%"
    DetailMetric.Intensity -> stringResource(R.string.unit_min)
    DetailMetric.ActiveKcal -> stringResource(R.string.unit_kcal)
    DetailMetric.Distance -> LocalUnitSystem.current.distanceUnit.symbol
    DetailMetric.Weight -> LocalUnitSystem.current.weightUnit.symbol
    DetailMetric.Vo2Max -> stringResource(R.string.unit_vo2max)
    DetailMetric.FitnessAge -> stringResource(R.string.fitness_unit_years)
    else -> null
}

/** Units spelled out for TalkBack (design.md 8). */
@Composable
internal fun unitSpoken(metric: DetailMetric): String? = when (metric) {
    DetailMetric.HeartRate -> stringResource(R.string.metric_unit_bpm_spoken)
    DetailMetric.Hrv -> stringResource(R.string.metric_unit_ms_spoken)
    DetailMetric.Spo2 -> stringResource(R.string.metric_unit_percent_spoken)
    DetailMetric.Intensity -> stringResource(R.string.metric_unit_min_spoken)
    DetailMetric.Distance -> unitWord(LocalUnitSystem.current.distanceUnit)
    DetailMetric.Weight -> unitWord(LocalUnitSystem.current.weightUnit)
    DetailMetric.Vo2Max -> stringResource(R.string.fitness_unit_vo2max_spoken)
    DetailMetric.FitnessAge -> stringResource(R.string.fitness_unit_years)
    else -> null
}

/** Sleep values are hours -> "7h 32m"; distance and weight 1 decimal; everything else integer. */
internal fun formatValue(metric: DetailMetric, value: Double): String = when (metric) {
    DetailMetric.Sleep -> Format.duration(value * 3600)

    DetailMetric.Distance, DetailMetric.Weight, DetailMetric.Vo2Max, DetailMetric.FitnessAge -> Format.decimal(
        value,
    )

    else -> Format.integer(value)
}

private fun signed(delta: Double, magnitude: String): String = when {
    delta > 0 -> "+$magnitude"
    delta < 0 -> "−$magnitude"
    else -> magnitude
}

/**
 * A Body Battery event's [impact] as a signed whole number in the locale's digits: `+12`, `−5`
 * (a true minus sign), `0`.
 */
internal fun eventImpactText(impact: Int): String =
    signed(impact.toDouble(), Format.integer(abs(impact)))

internal fun formatDelta(metric: DetailMetric, delta: Double): String =
    signed(delta, formatValue(metric, abs(delta)))
