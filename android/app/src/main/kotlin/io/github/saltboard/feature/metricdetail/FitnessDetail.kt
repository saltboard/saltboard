// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessAgeFactor
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ChartReferenceLine
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.describeUsualRange
import io.github.saltboard.core.ui.chart.levelTicks
import io.github.saltboard.core.ui.chart.yearLevels
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.fitnessPeriodText
import io.github.saltboard.core.ui.components.saltboardConnectedButtonShapes
import io.github.saltboard.core.ui.spokenMetricValue
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.unitOf
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/*
 * VO2max and fitness-age parts of the metric detail screen under the hero ([FitnessHero];
 * docs/ux-fitness-metrics.md sections 3 and 4): the History card with a level chart (VO2max points
 * + dashed carry-forward, fitness-age step line with actual/achievable reference lines) and "What
 * Garmin looks at".
 */

private val TooltipDayFormat: DateTimeFormatter get() = Format.formatter(
    DateSkeleton.WEEKDAY_DAY_MONTH,
)

private val TooltipDayYearFormat: DateTimeFormatter get() = Format.formatter(
    DateSkeleton.WEEKDAY_DAY_MONTH_YEAR,
)

/** The values the VO2max chart shows: running (`primary`) or cycling (`secondary`). */
internal fun MetricDetailUiState.vo2Values(): Map<LocalDate, Double> =
    if (vo2Sport == Vo2Sport.Cycling) history.secondary else history.primary

/**
 * History card of VO2max / fitness age: header with the resolved dates (VO2max: and the sport), the
 * 30D/90D/1Y/All selector, the Running/Cycling toggle (VO2max, only while both sports are current),
 * the level chart, its legend and the stats. VO2max on All draws the estimates as dots without a
 * line and the median of each year, and ends with [Vo2AllYearsFooter].
 */
@Composable
internal fun FitnessHistoryCard(
    state: MetricDetailUiState,
    onRange: (DetailRange) -> Unit,
    onSport: (Vo2Sport) -> Unit,
    onShowDay: (LocalDate) -> Unit,
    onShowEarlier: () -> Unit,
) {
    val metric = state.metric
    val isVo2 = metric == DetailMetric.Vo2Max
    val allYears = state.showsAllVo2Years
    val window = Vo2History.window(state)
    val values = if (isVo2) state.vo2Values() else state.history.primary
    // Kept while a point is dragged: all years are thousands of days.
    val series = remember(values, window) { MetricDetailMath.levelSeries(values, window) }
    val band =
        MetricDetailMath.usualBand(metric, state.history, state.date, state.range, vo2 = values)
    val dates = remember(window) { window.days() }
    val axisLabels = remember(window, state.range, Format.locale()) {
        MetricDetailMath.dayAxisLabels(window, state.range)
    }
    var selected by remember(state.range, window, state.vo2Sport) { mutableStateOf<Int?>(null) }
    val unit = unitOf(metric).orEmpty()
    val rangeText = MetricDetailMath.rangeLabel(window, state.range, monthsOnly = !isVo2)
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            HistoryHeader(
                stringResource(
                    when {
                        !isVo2 -> R.string.fitness_weekly
                        state.vo2Sport == Vo2Sport.Cycling -> R.string.fitness_vo2_history_cycling
                        else -> R.string.fitness_vo2_history_running
                    },
                    rangeText,
                ),
            )
            RangeSelector(metric.ranges, state.range, onRange)
            if (isVo2 && Vo2History.showsSwitch(state)) {
                SportToggle(state.vo2Sport, onSport)
            }
            if (series == null) {
                ChartPlaceholder(loading = state.historyLoading)
                if (allYears) Vo2AllYearsFooter(state, onShowEarlier, onSport)
                return@Column
            }
            val points = series.points
            val tooltipRes = when {
                !isVo2 -> R.string.fitness_age_tooltip
                state.vo2Sport == Vo2Sport.Cycling -> R.string.fitness_vo2_tooltip_cycling
                else -> R.string.fitness_vo2_tooltip_running
            }
            // All years name the year of each estimate.
            val tooltipDay = if (allYears) TooltipDayYearFormat else TooltipDayFormat
            // Filled in per point on demand: all years are hundreds of points.
            val tooltipPattern = stringResource(tooltipRes)
            val tooltip = { i: Int ->
                points.getOrNull(i)?.let { (index, value) ->
                    tooltipPattern.format(
                        Format.locale(),
                        dates[index].format(tooltipDay),
                        Format.decimal(value),
                    )
                }.orEmpty()
            }
            val lastIndex = (dates.size - 1).coerceAtLeast(1)
            // All years as dots: where they end is plain, so only a range without any is dashed.
            val dotsOnly = allYears && !series.onlyCarried
            val carry = series.carryFrom.takeUnless { dotsOnly }
            val years = if (allYears) Vo2History.yearMedians(state) else emptyList()
            val refs = if (isVo2) emptyList() else fitnessAgeReferenceLines(state)
            val ticks = remember(series, years, band) {
                val drawn = points.map { it.second } + years.map { it.median } +
                    listOfNotNull(band?.start, band?.endInclusive, series.carryFrom?.second)
                levelTicks(drawn, Vo2Trend.AXIS_SPAN).takeIf { isVo2 }
            }
            val description = if (isVo2) {
                vo2Description(dates, points, state.range, rangeText)?.let {
                    withUsualRange(it, band)
                }
            } else {
                ageDescription(
                    points.map {
                        it.second
                    },
                    state.range,
                )
            }
            SaltboardLineChart(
                x = points.map { it.first.toDouble() },
                y = points.map { it.second },
                height = SaltboardSizes.chartOnDetail,
                color = SaltboardTheme.colors.seriesSteps,
                xRange = 0.0..lastIndex.toDouble(),
                xLabels = axisLabels,
                unit = unit,
                stepped = !isVo2,
                showPoints = isVo2,
                yTicks = ticks,
                referenceLines = refs,
                band = band,
                // Dashed "no new estimate since" from the last value to the range end.
                secondaryX = carry?.let {
                    listOf(it.first.toDouble(), lastIndex.toDouble())
                }.orEmpty(),
                secondaryY = carry?.let { listOf(it.second, it.second) }.orEmpty(),
                // Any distance between two dots breaks the line.
                gapThreshold = if (dotsOnly) 0.0 else null,
                secondaryGapThreshold = null,
                levels = yearLevels(years, window),
                tooltip = tooltip,
                contentDescription = description,
                onSelect = { i -> selected = i },
            )
            if (dotsOnly) {
                Vo2YearMedians(years)
            } else if (isVo2) {
                Vo2Legends(band != null, series.onlyCarried)
            }
            selected?.let { i ->
                val point = points.getOrNull(i) ?: return@let
                val day = dates[point.first]
                SelectedPointRow(
                    tooltip(i),
                    day,
                    state.date,
                    onShowDay,
                    // The days end at [MetricDetailUiState.oldest]; the earlier years do not.
                    canShowDay = !day.isBefore(state.oldest),
                )
            }
            if (isVo2 && points.isNotEmpty()) {
                val inRange = points.map { it.second }
                StatsTiles(
                    listOf(
                        R.string.fitness_lowest to Format.decimal(inRange.min()),
                        R.string.fitness_highest to Format.decimal(inRange.max()),
                        R.string.fitness_updates to Format.integer(inRange.size),
                    ).map { (label, value) -> StatsTile(stringResource(label), value) },
                )
            }
            if (allYears) Vo2AllYearsFooter(state, onShowEarlier, onSport)
        }
    }
}

/** Dashed "Actual age" and dotted "Achievable" lines from the newest sample on or before the shown date. */
@Composable
private fun fitnessAgeReferenceLines(state: MetricDetailUiState): List<ChartReferenceLine> {
    val latest =
        MetricDetailMath.latestOnOrBefore(state.history.primary, state.date)?.first
            ?: return emptyList()
    val age = state.fitnessAges[latest] ?: return emptyList()
    return listOfNotNull(
        age.chronologicalAge?.takeIf { it > 0 }?.let {
            ChartReferenceLine(it.toDouble(), stringResource(R.string.fitness_ref_actual, it))
        },
        age.achievableFitnessAge?.takeIf { it > 0.0 }?.let {
            ChartReferenceLine(
                it,
                stringResource(R.string.fitness_ref_achievable, FitnessMath.roundHalfUp(it)),
                dotted = true,
            )
        },
    )
}

/** The VO2max chart in words; All names its dates ([rangeText]), as its years vary. */
@Composable
private fun vo2Description(
    dates: List<LocalDate>,
    points: List<Pair<Int, Double>>,
    range: DetailRange,
    rangeText: String,
): String? {
    if (points.isEmpty()) return null
    val values = points.map { it.second }
    val last = points.last()
    val allYears = range == DetailRange.All
    return pluralStringResource(
        if (allYears) R.plurals.fitness_vo2_all_desc else R.plurals.fitness_vo2_chart_desc,
        values.size,
        if (allYears) rangeText else fitnessPeriodText(range),
        values.size,
        Format.decimal(values.min()),
        Format.decimal(values.max()),
        Format.decimal(last.second),
        Format.date(
            dates[last.first],
            if (allYears) DateSkeleton.DAY_MONTH_YEAR_LONG else DateSkeleton.DAY_MONTH_LONG,
        ),
    )
}

@Composable
private fun ageDescription(values: List<Double>, range: DetailRange): String? {
    if (values.isEmpty()) return null
    return pluralStringResource(
        R.plurals.fitness_age_chart_desc,
        values.size,
        fitnessPeriodText(range),
        values.size,
        Format.decimal(values.min()),
        Format.decimal(values.max()),
    )
}

/** The VO2max chart's [description] and, with a [band], "Usual range ‹low› to ‹high› …". */
@Composable
private fun withUsualRange(description: String, band: ClosedFloatingPointRange<Double>?): String {
    if (band == null) return description
    return describeUsualRange(
        description,
        Format.decimal(band.start),
        spokenMetricValue(DetailMetric.Vo2Max, band.endInclusive),
    )
}

/** The VO2max chart's legends: the dots and dashes, the usual [banded] range, "no new estimate". */
@Composable
private fun Vo2Legends(banded: Boolean, onlyCarried: Boolean) {
    Legend(stringResource(R.string.fitness_vo2_legend))
    if (banded) {
        Legend(stringResource(R.string.fitness_vo2_band_legend, Format.integer(UsualBand.VO2MAX)))
    }
    if (onlyCarried) Legend(stringResource(R.string.fitness_vo2_no_new))
}

@Composable
private fun Legend(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Connected Running | Cycling toggle (same M3E button group as the range selector). */
@Composable
private fun SportToggle(selected: Vo2Sport, onSelect: (Vo2Sport) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        Vo2Sport.entries.forEachIndexed { i, sport ->
            val checked = sport == selected
            ToggleButton(
                checked = checked,
                onCheckedChange = {
                    if (!checked) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(sport)
                    }
                },
                shapes = saltboardConnectedButtonShapes(i, Vo2Sport.entries.size),
                modifier = Modifier.weight(1f).semantics {
                    role = Role.RadioButton
                    this.selected = checked
                },
            ) {
                Text(
                    stringResource(
                        if (sport ==
                            Vo2Sport.Running
                        ) {
                            R.string.fitness_running
                        } else {
                            R.string.fitness_cycling
                        },
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

/** "What Garmin looks at": Garmin's fitness-age inputs by priority, values only, no colour (section 4). */
@Composable
internal fun FitnessFactorsCard(factors: List<FitnessAgeFactor>) {
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.fitness_factors_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            factors.forEach { factor ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FactorRow(factor)
            }
        }
    }
}

@Composable
private fun FactorRow(factor: FitnessAgeFactor) {
    val label = stringResource(
        when (factor.kind) {
            FitnessAgeFactor.Kind.VigorousMinutes -> R.string.fitness_factor_vigorous_minutes
            FitnessAgeFactor.Kind.VigorousDays -> R.string.fitness_factor_vigorous_days
            FitnessAgeFactor.Kind.RestingHr -> R.string.fitness_factor_rhr
            FitnessAgeFactor.Kind.BodyFat -> R.string.fitness_factor_body_fat
            FitnessAgeFactor.Kind.Bmi -> R.string.fitness_factor_bmi
        },
    )
    val value = when (factor.kind) {
        FitnessAgeFactor.Kind.VigorousMinutes -> Format.integer(factor.value)

        FitnessAgeFactor.Kind.VigorousDays -> trimmed(factor.value)

        FitnessAgeFactor.Kind.RestingHr -> "${Format.integer(
            factor.value,
        )} ${stringResource(R.string.unit_bpm)}"

        FitnessAgeFactor.Kind.BodyFat -> "${Format.decimal(factor.value)}%"

        FitnessAgeFactor.Kind.Bmi -> Format.decimal(factor.value)
    }
    val target = factor.target?.let { trimmed(it) }
    val sub = when {
        factor.weeks != null && target != null -> stringResource(
            R.string.fitness_factor_average_target,
            factor.weeks,
            target,
        )

        target != null -> stringResource(R.string.fitness_factor_target, target)

        factor.measuredOn != null -> listOfNotNull(
            stringResource(
                R.string.fitness_factor_reading,
                Format.date(factor.measuredOn, DateSkeleton.DAY_MONTH_YEAR),
            ),
            stringResource(R.string.fitness_factor_older).takeIf { factor.stale },
        ).joinToString(" · ")

        factor.stale -> stringResource(R.string.fitness_factor_older)

        else -> null
    }
    Row(
        Modifier.fillMaxWidth().padding(
            vertical = SaltboardSpacing.xxs,
        ).semantics(mergeDescendants = true) {
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            sub?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(value, style = MaterialTheme.typography.titleMedium.tabularNumbers())
    }
}

/** `2` for whole numbers, else one decimal (Garmin's averages, e.g. 2.5 days). */
private fun trimmed(value: Double): String =
    if (value == kotlin.math.floor(value)) Format.integer(value) else Format.decimal(value)
