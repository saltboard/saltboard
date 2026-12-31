// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessAgeFactor
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ChartReferenceLine
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.describeUsualRange
import io.github.saltboard.core.ui.chart.yearLevels
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.fitnessPeriodText
import io.github.saltboard.core.ui.readInWords
import io.github.saltboard.core.ui.spokenLabel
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
    val isVo2 = state.metric == DetailMetric.Vo2Max
    // Kept while a point is dragged: all years are thousands of days.
    val shown = remember(state) { state.fitnessHistory() }
    val points = shown.series?.points.orEmpty()
    val window = shown.window
    var selected by remember(state.range, window, state.vo2Sport) { mutableStateOf<Int?>(null) }
    val rangeText = MetricDetailMath.rangeLabel(window, state.range, monthsOnly = !isVo2)
    val empty = HistoryEmpty(stringResource(R.string.metric_empty_range))
    HistoryFrame(
        state = state,
        dates = stringResource(state.fitnessDatesRes(), rangeText),
        onRange = onRange,
        empty = empty.takeIf { shown.series == null },
        stats = if (isVo2) vo2Tiles(points.map { it.second }) else emptyList(),
        switch = {
            if (isVo2 && Vo2History.showsSwitch(state)) SportToggle(state.vo2Sport, onSport)
        },
        footer = {
            if (state.showsAllVo2Years) Vo2AllYearsFooter(state, onShowEarlier, onSport)
        },
    ) {
        // All years name the year of each estimate.
        val tooltipDay = if (state.showsAllVo2Years) TooltipDayYearFormat else TooltipDayFormat
        // Filled in per point on demand: all years are hundreds of points.
        val tooltipPattern = stringResource(state.fitnessTooltipRes())
        val tooltip = { i: Int ->
            points.getOrNull(i)?.let { (index, value) ->
                tooltipPattern.format(
                    Format.locale(),
                    shown.days[index].format(tooltipDay),
                    Format.decimal(value),
                )
            }.orEmpty()
        }
        FitnessChart(state, shown, rangeText, tooltip, onSelect = { selected = it })
        if (shown.dotsOnly) {
            Vo2YearMedians(shown.years)
        } else if (isVo2) {
            Vo2Legends(shown.band != null, shown.series?.onlyCarried == true)
        }
        selected?.let { i ->
            val point = points.getOrNull(i) ?: return@let
            val day = shown.days[point.first]
            SelectedPointRow(
                tooltip(i),
                day,
                state.date,
                onShowDay,
                // The days end at [MetricDetailUiState.oldest]; the earlier years do not.
                canShowDay = !day.isBefore(state.oldest),
            )
        }
    }
}

/** The lowest and the highest of the [estimates] in the range and how many; nothing without any. */
@Composable
private fun vo2Tiles(estimates: List<Double>): List<StatsTile> {
    if (estimates.isEmpty()) return emptyList()
    return listOf(
        R.string.fitness_lowest to Format.decimal(estimates.min()),
        R.string.fitness_highest to Format.decimal(estimates.max()),
        R.string.fitness_updates to Format.integer(estimates.size),
    ).map { (label, value) -> StatsTile(stringResource(label), value) }
}

/**
 * The level chart of [shown]: the estimates of VO2max as dots on an axis of whole values, the
 * fitness age as steps with the lines of the actual and the achievable age.
 */
@Composable
private fun FitnessChart(
    state: MetricDetailUiState,
    shown: FitnessHistory,
    rangeText: String,
    tooltip: (Int) -> String,
    onSelect: (Int?) -> Unit,
) {
    val isVo2 = state.metric == DetailMetric.Vo2Max
    val points = shown.series?.points.orEmpty()
    val window = shown.window
    val axisLabels = remember(window, state.range, Format.locale()) {
        MetricDetailMath.dayAxisLabels(window, state.range)
    }
    val lastIndex = (shown.days.size - 1).coerceAtLeast(1)
    val carry = shown.carry
    val description = if (isVo2) {
        vo2Description(shown.days, points, state.range, rangeText)?.let {
            withUsualRange(it, shown.band)
        }
    } else {
        ageDescription(points.map { it.second }, state.range)
    }
    SaltboardLineChart(
        x = points.map { it.first.toDouble() },
        y = points.map { it.second },
        height = SaltboardSizes.chartOnDetail,
        color = SaltboardTheme.colors.seriesSteps,
        xRange = 0.0..lastIndex.toDouble(),
        xLabels = axisLabels,
        unit = unitOf(state.metric).orEmpty(),
        stepped = !isVo2,
        showPoints = isVo2,
        yTicks = shown.ticks,
        referenceLines = if (isVo2) emptyList() else fitnessAgeReferenceLines(state),
        band = shown.band,
        // Dashed "no new estimate since" from the last value to the range end.
        secondaryX = carry?.let { listOf(it.first.toDouble(), lastIndex.toDouble()) }.orEmpty(),
        secondaryY = carry?.let { listOf(it.second, it.second) }.orEmpty(),
        // Any distance between two dots breaks the line.
        gapThreshold = if (shown.dotsOnly) 0.0 else null,
        secondaryGapThreshold = null,
        levels = yearLevels(shown.years, window),
        tooltip = tooltip,
        contentDescription = description,
        onSelect = onSelect,
    )
}

/**
 * Dashed "Actual age" and dotted "Achievable" lines from the newest sample on or before the shown
 * date.
 */
@Composable
private fun fitnessAgeReferenceLines(state: MetricDetailUiState): List<ChartReferenceLine> {
    val ages = GarminAges.of(state.shownFitnessAge())
    return listOfNotNull(
        ages.actual?.let {
            ChartReferenceLine(it.toDouble(), stringResource(R.string.fitness_ref_actual, it))
        },
        ages.achievable?.let {
            ChartReferenceLine(
                it,
                stringResource(R.string.fitness_ref_achievable, Format.decimal(it)),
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
    LegendText(stringResource(R.string.fitness_vo2_legend))
    if (banded) {
        LegendText(
            stringResource(R.string.fitness_vo2_band_legend, Format.integer(UsualBand.VO2MAX)),
        )
    }
    if (onlyCarried) LegendText(stringResource(R.string.fitness_vo2_no_new))
}

/** "Running | Cycling": the sport whose VO2max the history shows. */
@Composable
internal fun SportToggle(selected: Vo2Sport, onSelect: (Vo2Sport) -> Unit) = ConnectedChoiceRow(
    options = Vo2Sport.entries,
    selected = selected,
    label = {
        stringResource(
            when (it) {
                Vo2Sport.Running -> R.string.fitness_running
                Vo2Sport.Cycling -> R.string.fitness_cycling
            },
        )
    },
    onSelect = onSelect,
    maxLines = 1,
    wraps = true,
)

/**
 * "What Garmin looks at": Garmin's fitness-age inputs by priority, values only, no colour (section
 * 4).
 */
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
        factor.weeks != null && target != null ->
            stringResource(R.string.fitness_factor_average_target, factor.weeks, target)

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
    val spokenSub = if (factor.weeks != null && target != null) {
        spokenLabel(R.string.fitness_factor_average_target, factor.weeks, target)
    } else {
        sub
    }
    Row(
        Modifier.fillMaxWidth().padding(
            vertical = SaltboardSpacing.xxs,
        ).semantics(mergeDescendants = true) {
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                Modifier.readInWords(label),
                style = MaterialTheme.typography.bodyLarge,
            )
            sub?.let {
                Text(
                    it,
                    Modifier.readInWords(it, spokenSub ?: it),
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
