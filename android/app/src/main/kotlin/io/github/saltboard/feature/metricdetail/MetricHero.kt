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
 * "Why is ‹metric› empty?" (docs/ux-empty-states.md section 6): a neutral, factual card for a
 * metric without any value in the shown year, with Open Garmin Connect. Never advice.
 */
@Composable
internal fun WhyEmptyCard(metric: DetailMetric) {
    val body = whyEmptyRes(metric) ?: return
    val context = LocalContext.current
    SaltboardHintCard(
        title = stringResource(R.string.metric_why_empty_title, stringResource(metric.titleRes())),
        body = stringResource(body),
        icon = Icons.Outlined.Info,
        tone = SaltboardHintTone.Neutral,
    ) { SaltboardOpenGarminConnectButton({ openGarminConnectApp(context) }) }
}

/** The body of the "why" card, or null for metrics every Garmin watch records. */
@StringRes
private fun whyEmptyRes(metric: DetailMetric): Int? = when (metric) {
    DetailMetric.Hrv -> R.string.metric_why_empty_hrv
    DetailMetric.Spo2 -> R.string.metric_why_empty_spo2
    DetailMetric.Sleep -> R.string.metric_why_empty_sleep
    DetailMetric.Weight -> R.string.metric_why_empty_weight
    DetailMetric.Vo2Max -> R.string.metric_why_empty_vo2max
    DetailMetric.FitnessAge -> R.string.metric_why_empty_fitness_age
    else -> null
}

// ---------------------------------------------------------------- hero

/**
 * The metric's icon (design.md 10.1) at the start of the hero: the duo-tone glyph in
 * `onSecondaryContainer` on a 48 dp `Cookie9Sided` in `secondaryContainer`, like the activity
 * glyph. Decorative: the hero's own description names the metric.
 */
@Composable
private fun HeroGlyph(metric: DetailMetric) {
    Box(
        Modifier
            .size(48.dp)
            .clip(saltboardShape(SaltboardShape.Cookie9))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        MetricIcon(metric.glyph, tint = MaterialTheme.colorScheme.onSecondaryContainer, duo = true)
    }
}

/**
 * The hero row: the metric's glyph, the selected day's value with its lines and, when the Weight
 * hero's backwards search failed, its Retry ([onRetryWeighIn]) at the end. Retry is its own
 * button beside the hero's merged node, and no taller than the hero, so the hero keeps its height.
 */
@Composable
internal fun HeroRow(state: MetricDetailUiState, onRetryWeighIn: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
    ) {
        HeroGlyph(state.metric)
        Box(Modifier.weight(1f)) { Hero(state) }
        if (state.weightHeroLine == WeightHeroLine.Failed) WeighInRetryButton(onRetryWeighIn)
    }
}

@Composable
private fun Hero(state: MetricDetailUiState) {
    if (state.metric.isFitnessEstimate) {
        FitnessHero(state)
        return
    }
    val metric = state.metric
    // Counters show 0 for a day Garmin answered for; measurements show "—" and say why
    // (docs/ux-empty-states.md section 6).
    val dayLoaded = !state.historyLoading && state.failedChunks == 0 && state.error == null
    // Weight: the latest weigh-in on or before the selected day (LatestWeighIn).
    val weighIn = if (metric == DetailMetric.Weight) {
        MetricDetailMath.heroWeighIn(
            state.weighIns,
            state.date,
            metric.displayFactor(LocalUnitSystem.current),
        )
    } else {
        null
    }
    val value = MetricEmptyRules.heroValue(metric, heroValue(state, weighIn), dayLoaded)
    val outOfDate = weighIn?.outOfDate == true
    val baseline = MetricDetailMath.baseline(state.history.primary, state.date)
    val qualifier = qualifierText(state, value)
    // Weight: what stands under the value when there is no weigh-in (loading, none, failed).
    val weightLine = state.weightHeroLine
    val gap = heroGapLine(state, value, weightLine)
    // Weight: the weigh-in's own date (never implying it is the selected day) and its composition.
    val weightLines = if (weighIn != null && value != null) {
        weightHeroLines(weighIn, state.today)
    } else {
        emptyList()
    }
    // Units as words for TalkBack ("80.4 kilograms", design.md 8), never the symbol.
    val spokenUnit = unitSpoken(metric) ?: unitOf(metric)
    val spokenValue = if (value != null) {
        listOfNotNull(formatValue(metric, value), spokenUnit).joinToString(" ")
    } else {
        gap ?: stringResource(R.string.metric_no_data_day)
    }
    val description = buildList {
        add(stringResource(metric.titleRes()))
        add(spokenValue)
        addAll(weightLines)
        qualifier?.let { add(it) }
    }.joinToString(", ")
    Column(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
            contentDescription = description
        },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
            Text(
                value?.let { formatValue(metric, it) }
                    ?: stringResource(R.string.today_value_missing),
                style = MaterialTheme.typography.displaySmall.metricNumber(),
                // Unknown (`—`) or an out-of-date weigh-in: muted, never a value of today.
                color = if (value == null || outOfDate) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.alignByBaseline(),
            )
            unitOf(metric)?.takeIf { value != null }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        weightLines.forEachIndexed { i, line ->
            // The history icon marks an out-of-date weigh-in on its date line only.
            LastWeighInLine(line, i == 0 && outOfDate, MaterialTheme.typography.labelLarge)
        }
        if (weightLine == WeightHeroLine.Loading) {
            WeighInLinePlaceholder()
        } else if (gap != null) {
            Text(
                gap,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (qualifier != null) {
            Text(
                qualifier,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (value != null) {
            val change = MetricDetailMath.changeVsUsual(metric, value, baseline)
            if (change != null && baseline != null) {
                ChangeVsUsual(metric, change, baseline.mean)
            } else if (usesBaseline(metric)) {
                Text(
                    stringResource(R.string.metric_building_baseline),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The line under a "—" hero: the Weight hero's own words ([weightGapText]) when its search found
 * none or failed, else the usual reason (docs/ux-empty-states.md section 6); none while the value
 * loads or when there is a value.
 */
@Composable
private fun heroGapLine(
    state: MetricDetailUiState,
    value: Double?,
    weight: WeightHeroLine?,
): String? = when {
    weight == WeightHeroLine.None || weight == WeightHeroLine.Failed -> weightGapText(weight)

    value != null || state.historyLoading || weight == WeightHeroLine.Loading -> null

    else -> heroGapText(
        MetricEmptyRules.heroGap(
            state.metric,
            state.date,
            state.today,
            offline = state.error is GarminException.Network,
        ),
    )
}

/** The reason line under a "—" hero (docs/ux-empty-states.md section 6). */
@Composable
private fun heroGapText(gap: HeroGap): String = stringResource(
    when (gap) {
        HeroGap.NotSyncedYet -> R.string.metric_gap_not_synced
        HeroGap.NoReadingDay -> R.string.metric_gap_no_reading_day
        HeroGap.NoReadingNight -> R.string.metric_gap_no_reading_night
        HeroGap.Offline -> R.string.metric_gap_offline
    },
)

private fun heroValue(state: MetricDetailUiState, weighIn: HeroWeighIn?): Double? =
    when (state.metric) {
        DetailMetric.Weight -> weighIn?.weight
        else -> state.history.primary[state.date]
    }

internal fun usesBaseline(metric: DetailMetric) = metric !in setOf(
    DetailMetric.Hrv,
    DetailMetric.Sleep,
    DetailMetric.Stress,
    DetailMetric.Weight,
) &&
    !metric.isFitnessEstimate

/** Garmin's own word where one exists (health.md: trust Garmin's classifications). */
@Composable
private fun qualifierText(state: MetricDetailUiState, value: Double?): String? =
    when (state.metric) {
        DetailMetric.Hrv -> when (state.history.labels[state.date]?.uppercase()) {
            "BALANCED" -> stringResource(R.string.hrv_balanced)
            "UNBALANCED" -> stringResource(R.string.hrv_unbalanced)
            "LOW" -> stringResource(R.string.hrv_low)
            "POOR" -> stringResource(R.string.hrv_poor)
            else -> if (value != null) stringResource(R.string.hrv_building) else null
        }

        DetailMetric.Sleep -> when (state.history.labels[state.date]?.uppercase()) {
            "EXCELLENT" -> stringResource(R.string.metric_sleep_excellent)
            "GOOD" -> stringResource(R.string.metric_sleep_good)
            "FAIR" -> stringResource(R.string.metric_sleep_fair)
            "POOR" -> stringResource(R.string.metric_sleep_poor)
            else -> null
        }

        DetailMetric.Stress -> value?.let {
            stringResource(
                when {
                    it <= 25 -> R.string.trends_stress_rest
                    it <= 50 -> R.string.trends_stress_low
                    it <= 75 -> R.string.trends_stress_medium
                    else -> R.string.trends_stress_high
                },
            )
        }

        else -> null
    }

@Composable
private fun ChangeVsUsual(metric: DetailMetric, change: Change, usual: Double) {
    val color = when (change.tone) {
        Tone.Good -> SaltboardTheme.colors.trendGood
        Tone.Attention -> SaltboardTheme.colors.trendWarn
        Tone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val usualText = formatValue(metric, usual)
    val word = when (change.direction) {
        Direction.Up -> stringResource(R.string.metric_above_usual, usualText)
        Direction.Down -> stringResource(R.string.metric_below_usual, usualText)
        Direction.Same -> stringResource(R.string.metric_same_as_usual, usualText)
    }
    val number = if (change.isPercent) {
        signed(
            change.delta,
            Format.integer(abs(change.delta)) + "%",
        )
    } else {
        formatDelta(metric, change.delta)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Icon(
            when (change.direction) {
                Direction.Up -> Icons.Filled.ArrowUpward
                Direction.Down -> Icons.Filled.ArrowDownward
                Direction.Same -> Icons.Filled.Remove
            },
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Text(
            if (change.direction == Direction.Same) word else "$number · $word",
            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
            color = color,
        )
    }
}

// ---------------------------------------------------------------- day chart
