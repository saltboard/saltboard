// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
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
import io.github.saltboard.core.metric.Vo2Status
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ChartReferenceLine
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.describeUsualRange
import io.github.saltboard.core.ui.components.FitnessChangeLine
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.fitnessChangeText
import io.github.saltboard.core.ui.glass.saltboardSheetContainerColor
import io.github.saltboard.core.ui.glass.saltboardSheetShape
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/*
 * VO2max and fitness-age parts of the metric detail screen (docs/ux-fitness-metrics.md sections 3 and 4): the
 * hero, the History card with a level chart (VO2max points + dashed carry-forward, fitness-age step line with
 * actual/achievable reference lines) and "What Garmin looks at".
 */

private val DayFormat: DateTimeFormatter get() = Format.formatter(DateSkeleton.DAY_TITLE)
private val TooltipDayFormat: DateTimeFormatter get() = Format.formatter(
    DateSkeleton.WEEKDAY_DAY_MONTH,
)

/** The values the VO2max chart shows: running (`primary`) or cycling (`secondary`). */
private fun MetricDetailUiState.vo2Values(): Map<LocalDate, Double> =
    if (vo2Sport == Vo2Sport.Cycling) history.secondary else history.primary

/**
 * Hero of the two fitness details: Garmin's number, the change over the range and plain context
 * lines (VO2max: [vo2Lines], with an info button while the estimate is stale).
 */
@Composable
internal fun FitnessHero(state: MetricDetailUiState) {
    val metric = state.metric
    val window = MetricDetailMath.window(state.date, state.range)
    val values = if (metric == DetailMetric.Vo2Max) state.vo2Values() else state.history.primary
    val latest = MetricDetailMath.latestOnOrBefore(values, state.date)
    val unit = unitOf(metric).orEmpty()
    if (latest == null) {
        if (!state.historyLoading) {
            Text(
                stringResource(
                    if (metric ==
                        DetailMetric.Vo2Max
                    ) {
                        R.string.fitness_vo2_none
                    } else {
                        R.string.fitness_age_none
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val (latestDate, latestValue) = latest
    val vo2 = if (metric == DetailMetric.Vo2Max) {
        FitnessMath.vo2Status(
            MetricDetailMath.vo2Estimates(state.history, state.vo2Sport),
            state.date,
        )
    } else {
        null
    }
    // VO2max: Garmin's own integer of the shown sport, the number the watch shows.
    val number = Format.integer(vo2?.latest?.rounded ?: FitnessMath.roundHalfUp(latestValue))
    val change = if (metric == DetailMetric.Vo2Max) {
        // Against the last estimate on or before the range start (the line's starting level).
        val reference = MetricDetailMath.latestOnOrBefore(values, window.start)?.takeIf {
            it.first !=
                latestDate
        }
        TrendMath.change(
            latestValue,
            reference?.second,
            FitnessMath.CHANGE_THRESHOLD,
            Polarity.HigherIsBetter,
        )
    } else {
        FitnessMath.fitnessAgeChange(values.filterKeys { it in window && !it.isAfter(state.date) })
    }
    val changeText = change?.let { fitnessChangeText(it, state.range) }
    val lines = if (vo2 != null) {
        vo2Lines(vo2, state.vo2Sport)
    } else {
        listOf(ageLine(state, latestDate))
    }
    val spoken = listOfNotNull(
        stringResource(metric.titleRes()),
        "$number ${unitSpoken(metric) ?: unit}",
        changeText,
    ) + lines.map { it.spoken }
    val description = spoken.joinToString(", ")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(
            modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {
                liveRegion = LiveRegionMode.Polite
                contentDescription = description
            },
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
                Text(
                    number,
                    style = MaterialTheme.typography.displaySmall.metricNumber(),
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    unit,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            if (change != null && changeText != null) FitnessChangeLine(change, changeText)
            lines.forEach {
                Text(
                    it.shown,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Outside the merged hero node: its own TalkBack button.
        if (vo2?.stale == true) Vo2StaleInfo()
    }
}

/** A hero line as shown (short date) and as TalkBack reads it (long date). */
internal data class HeroLine(val shown: String, val spoken: String)

/** A line with [date] as its last argument, after [values]. */
@Composable
private fun datedLine(@StringRes res: Int, date: LocalDate, vararg values: String): HeroLine =
    HeroLine(
        stringResource(res, *values, Format.date(date, DateSkeleton.DAY_MONTH)),
        stringResource(res, *values, Format.date(date, DateSkeleton.DAY_MONTH_LONG)),
    )

/**
 * The VO2max hero's lines (ux-fitness-metrics.md section 3): the last integer change ("Changed
 * from 41 to 42 on 12 Nov", or "No change since" the first estimate within 12 months), then the
 * estimate's day, or "No new estimate since" when it is more than [FitnessMath.STALE_DAYS] days
 * old.
 */
@Composable
internal fun vo2Lines(status: Vo2Status, sport: Vo2Sport): List<HeroLine> {
    val lastChange = status.step?.let {
        datedLine(
            R.string.fitness_vo2_changed,
            it.date,
            Format.integer(it.from),
            Format.integer(it.to),
        )
    } ?: status.unchangedSince?.let { datedLine(R.string.fitness_vo2_no_change_since, it) }
    val estimate = if (status.stale) {
        datedLine(R.string.fitness_vo2_stale, status.latest.date)
    } else {
        val text = stringResource(
            if (sport == Vo2Sport.Cycling) {
                R.string.fitness_vo2_cycling_estimate
            } else {
                R.string.fitness_vo2_running_estimate
            },
            status.latest.date.format(DayFormat),
        )
        HeroLine(text, text)
    }
    return listOfNotNull(lastChange, estimate)
}

/** The fitness-age hero's line: actual and achievable age from Garmin's response of [date]. */
@Composable
private fun ageLine(state: MetricDetailUiState, date: LocalDate): HeroLine {
    val age = state.fitnessAges[date]
    val actual = age?.chronologicalAge?.takeIf { it > 0 }
    val achievable = age?.achievableFitnessAge?.takeIf { it > 0.0 }?.let(FitnessMath::roundHalfUp)
    val text = when {
        actual != null && achievable != null -> stringResource(
            R.string.fitness_age_line,
            actual,
            achievable,
        )

        actual != null -> stringResource(R.string.fitness_age_line_no_achievable, actual)

        else -> stringResource(R.string.fitness_age_line_estimate)
    }
    return HeroLine(text, text)
}

/** ⓘ beside "No new estimate since": a sheet says which activities update VO2max. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Vo2StaleInfo() {
    var open by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.fitness_vo2_stale_why)
    IconButton(onClick = { open = true }, shapes = IconButtonDefaults.shapes()) {
        Icon(Icons.Outlined.Info, contentDescription = title)
    }
    if (!open) return
    ModalBottomSheet(
        onDismissRequest = { open = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = saltboardSheetShape(),
        containerColor = saltboardSheetContainerColor(),
    ) {
        Column(
            Modifier.padding(horizontal = SaltboardSpacing.l).padding(bottom = SaltboardSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.fitness_vo2_info),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/**
 * History card of VO2max / fitness age: header with the resolved dates, the 30D/90D/1Y/All selector, the
 * Running/Cycling toggle (VO2max, only when cycling values exist), the level chart, its legend and the stats.
 */
@Composable
internal fun FitnessHistoryCard(
    state: MetricDetailUiState,
    onRange: (DetailRange) -> Unit,
    onSport: (Vo2Sport) -> Unit,
    onShowDay: (LocalDate) -> Unit,
) {
    val metric = state.metric
    val isVo2 = metric == DetailMetric.Vo2Max
    val window = MetricDetailMath.window(state.date, state.range)
    val values = if (isVo2) state.vo2Values() else state.history.primary
    val series = MetricDetailMath.levelSeries(values, window)
    val band =
        MetricDetailMath.usualBand(metric, state.history, state.date, state.range, vo2 = values)
    val dates = window.days()
    var selected by remember(state.range, state.date, state.vo2Sport) { mutableStateOf<Int?>(null) }
    val unit = unitOf(metric).orEmpty()
    val rangeText = MetricDetailMath.rangeLabel(window, state.range, monthsOnly = !isVo2)
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            HistoryHeader(
                if (isVo2) rangeText else stringResource(R.string.fitness_weekly, rangeText),
            )
            RangeSelector(metric.ranges, state.range, onRange)
            if (isVo2 && state.history.secondary.keys.any { it in window }) {
                SportToggle(state.vo2Sport, onSport)
            }
            if (series == null) {
                ChartPlaceholder(loading = state.historyLoading)
                return@Column
            }
            val points = series.points
            val tooltipRes = when {
                !isVo2 -> R.string.fitness_age_tooltip
                state.vo2Sport == Vo2Sport.Cycling -> R.string.fitness_vo2_tooltip_cycling
                else -> R.string.fitness_vo2_tooltip_running
            }
            // Resolved up front: the chart calls its tooltip from a non-composable context.
            val tooltips = points.map { (index, value) ->
                stringResource(
                    tooltipRes,
                    dates[index].format(TooltipDayFormat),
                    Format.decimal(value),
                )
            }
            val lastIndex = (dates.size - 1).coerceAtLeast(1)
            val carry = series.carryFrom
            val refs = if (isVo2) emptyList() else fitnessAgeReferenceLines(state)
            val description = if (isVo2) {
                vo2Description(
                    points.map {
                        it.second
                    },
                    dates,
                    points,
                    state.range,
                )?.let { withUsualRange(it, band) }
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
                xLabels = MetricDetailMath.dayAxisLabels(window, state.range),
                unit = unit,
                stepped = !isVo2,
                showPoints = isVo2,
                referenceLines = refs,
                band = band,
                // Dashed "no new estimate since" from the last value to the range end.
                secondaryX = carry?.let {
                    listOf(it.first.toDouble(), lastIndex.toDouble())
                }.orEmpty(),
                secondaryY = carry?.let { listOf(it.second, it.second) }.orEmpty(),
                tooltip = { i -> tooltips.getOrElse(i) { "" } },
                contentDescription = description,
                onSelect = { i -> selected = i },
            )
            if (isVo2) Vo2Legends(band != null, series.onlyCarried)
            selected?.let { i ->
                val point = points.getOrNull(i) ?: return@let
                SelectedPointRow(tooltips[i], dates[point.first], state.date, onShowDay)
            }
            if (isVo2 && points.isNotEmpty()) {
                val inRange = points.map { it.second }
                StatsTiles(
                    listOf(
                        stringResource(R.string.fitness_lowest) to Format.decimal(inRange.min()),
                        stringResource(R.string.fitness_highest) to Format.decimal(inRange.max()),
                        stringResource(R.string.fitness_updates) to Format.integer(inRange.size),
                    ),
                )
            }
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

@Composable
private fun vo2Description(
    values: List<Double>,
    dates: List<LocalDate>,
    points: List<Pair<Int, Double>>,
    range: DetailRange,
): String? {
    if (values.isEmpty()) return null
    val last = points.last()
    return stringResource(
        R.string.fitness_vo2_chart_desc,
        periodText(range),
        values.size,
        Format.decimal(values.min()),
        Format.decimal(values.max()),
        Format.decimal(last.second),
        Format.date(dates[last.first], DateSkeleton.DAY_MONTH_LONG),
    )
}

@Composable
private fun ageDescription(values: List<Double>, range: DetailRange): String? {
    if (values.isEmpty()) return null
    return stringResource(
        R.string.fitness_age_chart_desc,
        periodText(range),
        values.size,
        Format.decimal(values.min()),
        Format.decimal(values.max()),
    )
}

@Composable
private fun periodText(range: DetailRange): String = stringResource(
    when (range) {
        DetailRange.D7, DetailRange.D30 -> R.string.fitness_period_30d
        DetailRange.D90 -> R.string.fitness_period_90d
        DetailRange.Y1 -> R.string.fitness_period_1y
        DetailRange.All -> R.string.fitness_period_all
    },
)

/** The VO2max chart's [description] and, with a [band], "Usual range ‹low› to ‹high› …". */
@Composable
private fun withUsualRange(description: String, band: ClosedFloatingPointRange<Double>?): String {
    if (band == null) return description
    val unit = stringResource(R.string.fitness_unit_vo2max_spoken)
    return describeUsualRange(
        description,
        Format.decimal(band.start),
        "${Format.decimal(band.endInclusive)} $unit",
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
                shapes = if (i ==
                    0
                ) {
                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                } else {
                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                },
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
