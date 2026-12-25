// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.BodyCompositionMath
import io.github.saltboard.core.metric.CompositionChange
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.MassChange
import io.github.saltboard.core.metric.MassDirection
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.chart.ChartLegend
import io.github.saltboard.core.ui.chart.ChartLegendItem
import io.github.saltboard.core.ui.chart.LegendMark
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SkeletonLine
import io.github.saltboard.core.ui.components.lastWeighInText
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.signed
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.data.repository.WeighInSearch
import java.time.LocalDate
import kotlin.math.abs

/*
 * The Weight detail screen's latest weigh-in and body composition (docs/ux-metric-detail.md
 * "Weight"): the hero's weigh-in date and composition line or why it has none, the History card
 * with the Weight · Body fat · Muscle switch (dots + 14-day average), and the composition change
 * card. Pure rules live in MetricDetailMath and BodyCompositionMath.
 */

/**
 * Under the Weight hero: "Last weigh-in 14 Jan" (the weigh-in's own day, never the selected day;
 * its year when not this year), its change against the one before it and that weigh-in's "Body fat 25.1 % · Muscle 41.6 kg · Body water
 * 55.2 %" when the scale measured them. [spoken] writes them for TalkBack: the month spelled out
 * and the mass in words ("41.6 kilograms").
 */
@Composable
internal fun weightHeroLines(
    weighIn: HeroWeighIn,
    today: LocalDate,
    spoken: Boolean = false,
): List<String> {
    val composition = listOfNotNull(
        weighIn.bodyFatPercent?.let {
            stringResource(R.string.today_weight_body_fat, Format.decimal(it))
        },
        weighIn.muscle?.let {
            stringResource(
                R.string.composition_muscle_value,
                if (spoken) spokenMass(it) else Bidi.inSentence(massText(it)),
            )
        },
        weighIn.bodyWaterPercent?.let {
            stringResource(R.string.composition_body_water_value, Format.decimal(it))
        },
    )
    val compositionLine = when {
        composition.isEmpty() -> null
        spoken -> spokenList(composition)
        else -> composition.joinToString(" · ")
    }
    return listOfNotNull(
        lastWeighInText(weighIn.date, today, long = spoken),
        weighIn.change?.let { weighInChangeText(it, today, spoken) },
        compositionLine,
    )
}

/** "−0.4 kg · Lower than on 2 Dec", or only the words when it is about the same. */
@Composable
private fun weighInChangeText(change: WeighInChange, today: LocalDate, spoken: Boolean): String {
    val day = Format.shortDate(change.since, today, long = spoken)
        .let { if (spoken) it else Bidi.inSentence(it) }
    val words = stringResource(
        when (change.change.direction) {
            Direction.Up -> R.string.trends_change_higher_on
            Direction.Down -> R.string.trends_change_lower_on
            Direction.Same -> R.string.trends_change_same_on
        },
        day,
    )
    if (change.change.direction == Direction.Same) return words
    val amount = abs(change.change.delta)
    if (spoken) return spokenParts(spokenMass(amount), words)
    return "${Bidi.inSentence(signed(change.change.delta, massText(amount)))} · $words"
}

/**
 * The Weight hero's line without a weigh-in: "No weigh-ins in the last 5 years" (the search's
 * bounded look-back, never "no weigh-ins at all") or "Couldn't load weigh-ins"; null otherwise.
 */
@Composable
internal fun weightGapText(line: WeightHeroLine?): String? = when (line) {
    WeightHeroLine.None -> pluralStringResource(
        R.plurals.weight_none_years,
        WeighInSearch.LOOK_BACK_YEARS,
        WeighInSearch.LOOK_BACK_YEARS,
    )

    WeightHeroLine.Failed -> stringResource(R.string.weight_load_failed)

    else -> null
}

/**
 * The Weight hero's date line while its weigh-in is not known yet: a pill as tall as "Last weigh-in
 * 14 Jan", so the hero does not grow when the weigh-in arrives.
 */
@Composable
internal fun WeighInLinePlaceholder() {
    SkeletonLine(
        MaterialTheme.colorScheme.surfaceContainerHighest,
        MaterialTheme.typography.labelLarge,
        WEIGH_IN_LINE_PLACEHOLDER_WIDTH,
    )
}

/**
 * Retry beside the Weight hero after its backwards search failed: runs only the search again
 * ([onRetry]). Its own button, outside the hero's merged node, which reads "Couldn't load
 * weigh-ins".
 */
@Composable
internal fun WeighInRetryButton(onRetry: () -> Unit) {
    TextButton(
        onClick = onRetry,
        shapes = saltboardButtonShapes(),
        modifier = Modifier.heightIn(min = SaltboardSizes.minTouchTarget),
    ) {
        Text(stringResource(R.string.action_retry))
    }
}

/**
 * The Weight hero's line under its value ([MetricDetailMath.weightHeroLine]); null for other
 * metrics.
 */
internal val MetricDetailUiState.weightHeroLine: WeightHeroLine?
    get() = if (metric == DetailMetric.Weight) {
        MetricDetailMath.weightHeroLine(
            MetricDetailMath.heroWeighIn(weighIns, date),
            weighInSearch,
            historyLoading,
            isToday,
        )
    } else {
        null
    }

/**
 * True when "Add a weigh-in in Garmin Connect" shows under the Weight hero: the selected day is
 * today and the latest weigh-in is out of date, or the search found none in its look-back. Never on
 * a past day.
 */
internal fun showsAddWeighInHint(state: MetricDetailUiState): Boolean {
    if (state.metric != DetailMetric.Weight || !state.isToday) return false
    val outOfDate = MetricDetailMath.heroWeighIn(state.weighIns, state.date)?.outOfDate == true
    return outOfDate || state.weightHeroLine == WeightHeroLine.None
}

/** Width of [WeighInLinePlaceholder]: about "Last weigh-in 14 Jan" in English. */
private val WEIGH_IN_LINE_PLACEHOLDER_WIDTH = 140.dp

/** A mass in the user's weight unit (the history is already converted): "41.6 kg". */
@Composable
private fun massText(value: Double): String =
    "${Format.decimal(value)} ${LocalUnitSystem.current.weightUnit.symbol}"

/** [massText] for screen readers: "41.6 kilograms". */
@Composable
private fun spokenMass(value: Double): String =
    spokenMeasure(Measure(Format.decimal(value), LocalUnitSystem.current.weightUnit))

/** A metric value with its unit: "80.4 kg", "25.1 %". */
@Composable
private fun compositionValueText(metric: CompositionMetric, value: Double): String = when (metric) {
    CompositionMetric.BodyFat, CompositionMetric.BodyWater -> stringResource(
        R.string.composition_percent_value,
        Format.decimal(value),
    )

    else -> massText(value)
}

/** [compositionValueText] for screen readers: a mass in words, a percentage as written. */
@Composable
private fun spokenCompositionValue(metric: CompositionMetric, value: Double): String =
    when (metric) {
        CompositionMetric.BodyFat, CompositionMetric.BodyWater ->
            compositionValueText(metric, value)

        else -> spokenMass(value)
    }

@Composable
private fun compositionLabel(metric: CompositionMetric): String = stringResource(
    when (metric) {
        CompositionMetric.Weight -> R.string.trends_weight_title
        CompositionMetric.BodyFat -> R.string.composition_body_fat
        CompositionMetric.Muscle -> R.string.composition_muscle
        CompositionMetric.BodyWater -> R.string.composition_body_water
    },
)

/**
 * Weight History card (§E.3): range selector, the composition switch (only when the scale measured
 * body fat, muscle or body water), one metric at a time on a day axis — dots for weigh-ins, a
 * solid 14-day average line where 3+ weigh-ins fall in 14 days, readable however dense the
 * weigh-ins are (#136) — its legend, then min / avg / max of the metric's weigh-ins in the
 * range. [chosen] is the switch's choice, held by the screen so every day of the pager shows the
 * same metric; [onChoose] changes it.
 */
@Composable
internal fun WeightHistoryCard(
    state: MetricDetailUiState,
    chosen: CompositionMetric,
    onChoose: (CompositionMetric) -> Unit,
    onRange: (DetailRange) -> Unit,
    onShowDay: (LocalDate) -> Unit,
) {
    val metrics = MetricDetailMath.compositionMetrics(state.history)
    val metric = if (chosen in metrics) chosen else CompositionMetric.Weight
    val window = MetricDetailMath.window(state.date, state.range)
    val all = MetricDetailMath.compositionValues(state.history, metric)
    val values = all.filterKeys { it in window }.toSortedMap()
    // The trend uses the weigh-ins before the window too, so its line starts at the window's first
    // day.
    val trend = remember(all) {
        BodyCompositionMath.trend(all)
    }.filterKeys { it in window }.toSortedMap()
    var selected by remember(values.size, state.range, metric) { mutableStateOf<Int?>(null) }
    val label = compositionLabel(metric)

    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            HistoryHeader(MetricDetailMath.rangeLabel(window, state.range))
            RangeSelector(state.metric.ranges, state.range, onRange)
            if (metrics.isNotEmpty()) {
                ConnectedChoiceRow(
                    metrics,
                    metric,
                    label = { compositionLabel(it) },
                    onSelect = onChoose,
                )
            }
            if (values.isEmpty()) {
                ChartPlaceholder(
                    loading = state.historyLoading,
                    emptyText = when (state.range) {
                        DetailRange.Y1, DetailRange.All ->
                            stringResource(R.string.metric_empty_range_year)

                        else -> stringResource(
                            R.string.metric_empty_range_days,
                            label,
                            state.range.days,
                        )
                    },
                    emptyHint = if (metric == CompositionMetric.Weight) {
                        stringResource(R.string.metric_empty_range_hint).takeUnless {
                            state.range.isLong
                        }
                    } else {
                        stringResource(R.string.composition_empty_hint)
                    },
                )
                if (!state.historyLoading) {
                    val dash = stringResource(R.string.today_value_missing)
                    StatsTiles(
                        listOf(R.string.metric_min, R.string.metric_avg, R.string.metric_max)
                            .map { StatsTile(stringResource(it), dash) },
                    )
                }
                return@Column
            }
            val days = values.keys.toList()
            val tooltips = days.map { d ->
                "${Format.date(d, DateSkeleton.WEEKDAY_DAY_MONTH)} · " +
                    Bidi.inSentence(compositionValueText(metric, values.getValue(d)))
            }
            val stats = MetricDetailMath.stats(values.values.toList())!!
            val description = pluralStringResource(
                R.plurals.metric_history_desc,
                values.size,
                label,
                values.size,
                spokenCompositionValue(metric, stats.avg),
                spokenCompositionValue(metric, stats.min),
                spokenCompositionValue(metric, stats.max),
            )
            SaltboardLineChart(
                x = days.map { MetricDetailMath.dayIndex(window, it).toDouble() },
                y = days.map { values.getValue(it) },
                height = SaltboardSizes.chartOnDetail,
                color = SaltboardTheme.colors.seriesSteps,
                xRange = 0.0..(window.days().size - 1).coerceAtLeast(1).toDouble(),
                xLabels = MetricDetailMath.dayAxisLabels(window, state.range),
                // Dots only: single weigh-ins are noisy (§E.2); the trend is the joined line.
                gapThreshold = 0.0,
                showPoints = true,
                secondaryX = trend.keys.map { MetricDetailMath.dayIndex(window, it).toDouble() },
                secondaryY = trend.values.toList(),
                secondaryGapThreshold = BodyCompositionMath.TREND_DAYS.toDouble(),
                secondarySolid = true,
                tooltip = { i -> tooltips.getOrElse(i) { "" } },
                contentDescription = description,
                onSelect = { i -> selected = i },
            )
            WeightLegend(hasTrend = trend.size >= 2)
            selected?.let { i ->
                val day = days.getOrNull(i) ?: return@let
                SelectedPointRow(tooltips[i], day, state.date, onShowDay)
            }
            StatsTiles(
                listOf(
                    R.string.metric_min to stats.min,
                    R.string.metric_avg to stats.avg,
                    R.string.metric_max to stats.max,
                ).map { (label, value) ->
                    StatsTile(
                        stringResource(label),
                        compositionValueText(metric, value),
                        spokenCompositionValue(metric, value),
                    )
                },
            )
            WeighInCount(state, values.size)
        }
    }
}

/**
 * What the Weight chart's marks are: the weigh-in dots and, when drawn, the 14-day average line;
 * without one, why there is none.
 */
@Composable
private fun WeightLegend(hasTrend: Boolean) {
    ChartLegend(
        listOfNotNull(
            ChartLegendItem(
                LegendMark.Dots,
                stringResource(R.string.composition_legend_weigh_ins),
                SaltboardTheme.colors.seriesSteps,
            ),
            ChartLegendItem(
                LegendMark.Line,
                stringResource(
                    R.string.composition_legend_average,
                    Format.integer(BodyCompositionMath.TREND_DAYS),
                ),
            ).takeIf { hasTrend },
        ),
    )
    if (!hasTrend) {
        Text(
            stringResource(
                R.string.composition_legend_no_trend,
                Format.integer(BodyCompositionMath.TREND_DAYS),
                Format.integer(BodyCompositionMath.TREND_MIN_WEIGH_INS),
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Composition change of the range (§E.3): fat mass, muscle and weight, first 3 vs last 3 weigh-ins
 * with body fat. Arrow + amount + words, never colour. Shown for 30D and longer once the range has
 * body fat; with too few weigh-ins it says what it needs.
 */
@Composable
internal fun CompositionChangeCard(state: MetricDetailUiState) {
    if (state.range.days < DetailRange.D30.days || state.history.bodyFat.isEmpty()) return
    val threshold = LocalUnitSystem.current.weight(BodyCompositionMath.MASS_THRESHOLD_KG)
    val change = MetricDetailMath.compositionChange(
        state.history,
        state.date,
        state.range,
        threshold,
    )
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.composition_change_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            if (change == null) {
                Text(
                    stringResource(
                        R.string.composition_change_needs,
                        Format.integer(2 * BodyCompositionMath.GROUP_SIZE),
                        Format.integer(BodyCompositionMath.MIN_GROUP_GAP_DAYS / 7),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            ChangeRows(change)
        }
    }
}

@Composable
private fun ChangeRows(change: CompositionChange) {
    ChangeRow(stringResource(R.string.composition_fat_mass), change.fatMass)
    change.muscle?.let { ChangeRow(stringResource(R.string.composition_muscle), it) }
    ChangeRow(stringResource(R.string.trends_weight_title), change.weight)
    if (change.isRecomposition) {
        Text(
            stringResource(R.string.composition_recomposition),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Text(
        stringResource(
            R.string.composition_change_caption,
            Format.dateRange(change.from, change.to, DateSkeleton.DAY_MONTH_YEAR),
            Format.integer(BodyCompositionMath.GROUP_SIZE),
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * The size of [change] with its direction: "1.2 kg lower", "about the same"; [spoken] writes it for
 * TalkBack, "1.2 kilograms lower", in words that fit every form of the unit.
 */
@Composable
private fun changeWords(change: MassChange, spoken: Boolean = false): String {
    val delta = abs(change.deltaKg)
    val amount = if (spoken) spokenMass(delta) else Bidi.inSentence(massText(delta))
    val words = when (change.direction) {
        MassDirection.UP ->
            if (spoken) R.string.change_higher else R.string.composition_change_higher

        MassDirection.DOWN ->
            if (spoken) R.string.change_lower else R.string.composition_change_lower

        MassDirection.SAME -> return stringResource(R.string.composition_change_same)
    }
    return stringResource(words, amount)
}

/** "Fat mass   ↓ 1.2 kg lower": one TalkBack text with the mass in words, neutral colour. */
@Composable
private fun ChangeRow(label: String, change: MassChange) {
    val words = changeWords(change)
    val spoken = spokenParts(label, changeWords(change, spoken = true))
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(
            when (change.direction) {
                MassDirection.UP -> Icons.Filled.ArrowUpward
                MassDirection.DOWN -> Icons.Filled.ArrowDownward
                MassDirection.SAME -> Icons.Filled.Remove
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Text(words, style = MaterialTheme.typography.labelLarge.tabularNumbers())
    }
}
