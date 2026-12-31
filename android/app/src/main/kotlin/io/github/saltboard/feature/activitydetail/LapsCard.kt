// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.chart.ChartBackdrop
import io.github.saltboard.core.ui.chart.DivergingBar
import io.github.saltboard.core.ui.chart.DivergingBarStyle
import io.github.saltboard.core.ui.chart.SaltboardDivergingBarChart
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenSentences
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.unbroken
import io.github.saltboard.core.units.UnitSystem
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** "Lap 8", "Split 3" or "Interval 2": the entry with [number] of [model]. */
@Composable
internal fun lapName(model: LapsModel, number: Int): String = stringResource(
    when (model.kind) {
        LapCardKind.Laps -> R.string.act_lap_number
        LapCardKind.Splits -> R.string.act_split_number
        LapCardKind.Intervals -> R.string.act_interval_number
    },
    number,
)

/** The string resource for the card's units: [metric] or [imperial]. */
internal fun LapsModel.imperial(metric: Int, imperial: Int): Int = if (units ==
    UnitSystem.Imperial
) {
    imperial
} else {
    metric
}

/** A value in the axis unit as text: `7:41` for paces, `27.2` for km/h or mph. */
internal fun axisText(axis: LapAxis, value: Double): String =
    if (axis == LapAxis.Speed) Format.decimal(value) else ActivityFormat.minutesSeconds(value)

/**
 * The laps card. The bar and the row of the [selected] lap are marked (null = the whole activity).
 */
@Composable
fun LapsCard(
    laps: LapsUi,
    color: Color,
    accent: Color,
    selected: Int?,
    modifier: Modifier = Modifier,
) {
    val model = laps.model
    val chart = remember(model) { lapChart(model) }
    SaltboardCard(modifier) {
        Column(
            Modifier.padding(vertical = SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            LapsHeading(model, Modifier.padding(horizontal = SaltboardSpacing.cardPadding))
            if (chart != null) {
                Column(Modifier.padding(horizontal = SaltboardSpacing.cardPadding)) {
                    LapChart(model, chart, color, selected)
                    chartNote(model)?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            LapTable(model, color, accent, selected)
        }
    }
}

/** "Laps 9" and under it where they come from: "Auto lap every 1 km". */
@Composable
internal fun LapsHeading(model: LapsModel, modifier: Modifier = Modifier) {
    Column(modifier) {
        LapsTitle(model)
        lapsSubtitle(model)?.let {
            WholeWordsText(
                it,
                MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LapsTitle(model: LapsModel) {
    val title = when (model.kind) {
        LapCardKind.Laps -> stringResource(R.string.act_laps_title)
        LapCardKind.Splits -> stringResource(R.string.act_splits_title)
        LapCardKind.Intervals -> stringResource(R.string.act_intervals_title)
    }
    val repeat = model.repeatMeters
    val extra = when {
        model.kind == LapCardKind.Splits -> stringResource(
            model.imperial(R.string.act_splits_per_km, R.string.act_splits_per_mi),
        )

        // One isolate around the whole: with an inner one Arabic draws the unit before the number.
        repeat != null -> Bidi.isolate(
            stringResource(
                R.string.act_intervals_repeat,
                model.workCount,
                Bidi.strip(unbroken(model.distanceText(repeat))),
            ),
        )

        else -> Format.integer(model.selectable.size)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            extra,
            style = MaterialTheme.typography.titleMedium.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * A distance in the laps' own unit: "100 m", "1 km", "1.50 km"; "1 mi", "0.25 mi", "328 ft" in
 * imperial units; "100 yd" in a yard pool.
 */
internal fun LapsModel.distanceText(meters: Double): String =
    lapDistance(meters)?.let { Bidi.isolate("${it.number} ${it.unit}") } ?: ""

/** [distanceText] for screen readers: "100 meters", "1 kilometer"; null without a distance. */
@Composable
internal fun LapsModel.spokenDistance(meters: Double): String? =
    lapDistance(meters)?.let { spokenValue(it.number, it.unit) }

/**
 * A lap's distance as in the lap's stats ([lapLength]), but whole kilometers or miles without
 * decimals.
 */
private fun LapsModel.lapDistance(meters: Double): StatValue? {
    val swim = sport == LapSport.PoolSwim || sport == LapSport.OpenWater
    if (swim) return lapLength(meters)
    val units = lengthUnits
    return ActivityFormat.distance(meters, units)?.let {
        val whole = units.distance(meters)
        if (it.unit == units.distanceUnit.symbol && abs(whole - whole.roundToInt()) < 1e-6) {
            it.copy(number = Format.integer(whole))
        } else {
            it
        }
    }
}

/**
 * Units of lap distances that are not a swim's: the card's, except for rowing, whose laps are in
 * meters in both unit systems, like its split.
 */
internal val LapsModel.lengthUnits: UnitSystem
    get() = if (axis.per != null) UnitSystem.Metric else units

@Composable
private fun lapsSubtitle(model: LapsModel): String? = when {
    model.columns == LapColumns.Pool -> model.poolLengthMeters?.let {
        stringResource(R.string.act_laps_pool, unbroken(model.distanceText(it)))
    }

    model.columns == LapColumns.Workout -> stringResource(R.string.act_laps_workout)

    model.computed -> stringResource(R.string.act_splits_computed)

    model.autoLapMeters != null -> stringResource(
        R.string.act_laps_auto,
        unbroken(model.distanceText(model.autoLapMeters)),
    )

    else -> stringResource(R.string.act_laps_button)
}

@Composable
private fun chartNote(model: LapsModel): String? = when {
    model.elevation != null -> stringResource(R.string.act_laps_elevation_note)
    model.columns == LapColumns.Workout -> stringResource(R.string.act_laps_grey_note)
    model.columns == LapColumns.Pool -> stringResource(R.string.act_laps_rest_note)
    else -> null
}

@Composable
private fun LapChart(model: LapsModel, chart: LapChartModel, color: Color, selected: Int?) {
    val axis = model.axis
    val bars = lapBars(model, chart, selected)
    // Axis labels: the faster end on top. Paces: average - span on top; speed: average + span.
    val top = if (axis.lowerIsFaster) chart.average - chart.span else chart.average + chart.span
    val bottom = if (axis.lowerIsFaster) chart.average + chart.span else chart.average - chart.span
    val description = lapChartDescription(model, chart)
    val profile = model.elevation
    val backdrop = profile?.let { p ->
        val maxD = p.distanceMeters.last().takeIf { it > 0.0 } ?: return@let null
        val minA = p.altitudeMeters.min()
        val range = (p.altitudeMeters.max() - minA).takeIf { it > 0.0 } ?: return@let null
        ChartBackdrop(
            x = p.distanceMeters.map { (it / maxD).toFloat() },
            y = p.altitudeMeters.map { ((it - minA) / range * 0.9).toFloat() },
        )
    }
    SaltboardDivergingBarChart(
        bars = bars,
        span = chart.span,
        color = color,
        upLabel = "▲ " + stringResource(R.string.act_laps_faster),
        downLabel = "▼ " + stringResource(R.string.act_laps_slower),
        topAxis = axisText(axis, top.coerceAtLeast(0.0)),
        zeroAxis = axisText(axis, chart.average),
        bottomAxis = axisText(axis, bottom.coerceAtLeast(0.0)),
        description = description,
        backdrop = backdrop,
    )
}

/**
 * The bars of [chart]; the [selected] lap, or without one the fastest, stands out and is labelled.
 */
private fun lapBars(model: LapsModel, chart: LapChartModel, selected: Int?): List<DivergingBar> {
    val axis = model.axis
    return chart.bars.map { bar ->
        val segment = model.segments[bar.segmentIndex]
        val style = when {
            bar.restTick -> DivergingBarStyle.Tick

            !bar.role.isWork -> DivergingBarStyle.Grey

            bar.isStub -> DivergingBarStyle.Stub

            selected != null -> if (bar.number ==
                selected
            ) {
                DivergingBarStyle.Strong
            } else {
                DivergingBarStyle.Faint
            }

            bar.isFastest -> DivergingBarStyle.Strong

            else -> DivergingBarStyle.Muted
        }
        val value = axis.of(segment.speed, model.units)
        val labelled = if (selected != null) bar.number == selected else bar.isFastest
        DivergingBar(
            weight = bar.weight,
            // A short lap beyond the axis has no bar, only its row in the table.
            value = bar.delta.takeUnless { bar.isStub && chart.leavesAxis(bar) },
            style = style,
            number = bar.number?.let(Format::integer),
            directLabel = if (labelled &&
                value != null
            ) {
                (if (bar.isFastest) "★ " else "") + axisText(axis, value)
            } else {
                null
            },
            tooltip = value?.let {
                listOfNotNull(bar.number?.let(Format::integer), axisText(axis, it))
                    .joinToString(" · ")
            },
        )
    }
}

/**
 * "Pace compared with the average of 8:24 per kilometer. Fastest: Lap 8, 7:41 per kilometer, 43
 * seconds faster than average. Slowest: Lap 6, 8:44 per kilometer."
 */
@Composable
private fun lapChartDescription(model: LapsModel, chart: LapChartModel): String {
    val axis = model.axis
    val fastest = model.fastest
    val slowest = model.segments.filter {
        it.role.isWork && !it.isStub && it.speed != null
    }.minByOrNull { it.speed!! }
    return spokenSentences(
        stringResource(
            R.string.act_laps_chart_description,
            stringResource(
                if (axis ==
                    LapAxis.Speed
                ) {
                    R.string.act_chart_speed
                } else {
                    R.string.act_chart_pace
                },
            ),
            spokenPace(model, chart.average),
        ),
        fastest?.let { f ->
            val v = axis.of(f.speed, model.units) ?: return@let null
            stringResource(
                R.string.act_laps_chart_fastest,
                rowName(model, f),
                spokenPace(model, v),
                vsSpoken(axis, f.vsAverage, model.units),
            )
        },
        slowest?.takeIf { fastest != null && it != fastest }?.let { s ->
            val v = axis.of(s.speed, model.units) ?: return@let null
            stringResource(
                R.string.act_laps_chart_slowest,
                rowName(model, s),
                spokenPace(model, v),
            )
        },
    )
}

/**
 * "29 seconds faster than average", "0.4 kilometers per hour slower than average" for TalkBack;
 * "same as average" exactly when the row shows no difference ([isShownAsZero]).
 */
@Composable
internal fun vsSpoken(axis: LapAxis, delta: Double?, units: UnitSystem): String {
    if (delta == null || isShownAsZero(axis, delta)) {
        return stringResource(R.string.act_lap_same_as_avg)
    }
    val faster = if (axis.lowerIsFaster) delta < 0 else delta > 0
    val amount = if (axis == LapAxis.Speed) {
        spokenMeasure(Measure(axisText(axis, abs(delta)), units.speedUnit))
    } else {
        // Whole seconds first, as the row rounds them: 59.6 s is a minute.
        spokenActivityDuration(abs(delta).roundToLong().toDouble(), withSeconds = true)
    }
    return stringResource(
        if (faster) R.string.act_lap_faster_by else R.string.act_lap_slower_by,
        amount,
    )
}

/** Whether a difference of [delta] on [axis] rounds to nothing in the row ("0:00", "0.0"). */
internal fun isShownAsZero(axis: LapAxis, delta: Double): Boolean =
    axisText(axis, abs(delta)) == axisText(axis, 0.0)
