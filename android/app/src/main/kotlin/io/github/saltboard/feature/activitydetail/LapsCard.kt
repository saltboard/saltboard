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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.chart.ChartBackdrop
import io.github.saltboard.core.ui.chart.DivergingBar
import io.github.saltboard.core.ui.chart.DivergingBarStyle
import io.github.saltboard.core.ui.chart.SaltboardDivergingBarChart
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenValue
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** One-word noun for a lap of [model] ("lap", "split", "interval"). */
@Composable
private fun lapNoun(model: LapsModel): String = when (model.kind) {
    LapCardKind.Laps -> stringResource(R.string.act_noun_lap)
    LapCardKind.Splits -> stringResource(R.string.act_noun_split)
    LapCardKind.Intervals -> stringResource(R.string.act_noun_interval)
}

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
 * The laps card. [selected] is the selected lap number (null = whole activity); [onSelect] toggles a lap (the
 * caller returns to the whole activity when the selected one is tapped again and scrolls to the top).
 */
@Composable
fun LapsCard(laps: LapsUi, color: Color, accent: Color, selected: Int?, onSelect: (Int) -> Unit) {
    val model = laps.model
    val chart = remember(model) { lapChart(model) }
    SaltboardCard {
        Column(
            Modifier.padding(vertical = SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Column(Modifier.padding(horizontal = SaltboardSpacing.cardPadding)) {
                LapsTitle(model)
                Text(
                    lapsSubtitle(model),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (chart != null) {
                Column(Modifier.padding(horizontal = SaltboardSpacing.cardPadding)) {
                    LapChart(model, chart, color, selected, onSelect)
                    chartNote(model)?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            LapTable(model, color, accent, selected, onSelect)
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
                Bidi.strip(model.distanceText(repeat)),
            ),
        )

        else -> Format.integer(model.selectable.size)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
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
 * A lap's distance: whole yards in a yard pool, else in [lengthUnits], whole kilometers or miles
 * without decimals, otherwise as in the stats.
 */
private fun LapsModel.lapDistance(meters: Double): StatValue? {
    if (axis.per?.unit == LengthUnit.Yards) return ActivityFormat.length(meters, LengthUnit.Yards)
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
 * Units of lap distances: the card's, except swims and rowing, whose paces are per a fixed length
 * ([LapAxis.per]): their laps never follow the setting, like the lap's stats.
 */
internal val LapsModel.lengthUnits: UnitSystem
    get() = if (axis.per != null) UnitSystem.Metric else units

@Composable
private fun lapsSubtitle(model: LapsModel): String {
    val source = when {
        model.columns == LapColumns.Pool -> model.poolLengthMeters?.let {
            stringResource(R.string.act_laps_pool, model.distanceText(it))
        }

        model.columns == LapColumns.Workout -> stringResource(R.string.act_laps_workout)

        model.computed -> stringResource(R.string.act_splits_computed)

        model.autoLapMeters != null -> stringResource(
            R.string.act_laps_auto,
            model.distanceText(model.autoLapMeters),
        )

        else -> stringResource(R.string.act_laps_button)
    }
    val hint = when {
        model.columns == LapColumns.Pool -> stringResource(R.string.act_laps_tap_interval)
        model.kind == LapCardKind.Splits -> stringResource(R.string.act_laps_tap_split)
        else -> stringResource(R.string.act_laps_tap_lap)
    }
    return listOfNotNull(source, hint).joinToString(" · ")
}

@Composable
private fun chartNote(model: LapsModel): String? = when {
    model.elevation != null -> stringResource(R.string.act_laps_elevation_note)
    model.columns == LapColumns.Workout -> stringResource(R.string.act_laps_grey_note)
    model.columns == LapColumns.Pool -> stringResource(R.string.act_laps_rest_note)
    else -> null
}

@Composable
private fun LapChart(
    model: LapsModel,
    chart: LapChartModel,
    color: Color,
    selected: Int?,
    onSelect: (Int) -> Unit,
) {
    val axis = model.axis
    val noun = lapNoun(model)
    val bars = chart.bars.map { bar ->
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
            value = bar.delta,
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
    // Axis labels: the faster end on top. Paces: average - span on top; speed: average + span.
    val top = if (axis.lowerIsFaster) chart.average - chart.span else chart.average + chart.span
    val bottom = if (axis.lowerIsFaster) chart.average + chart.span else chart.average - chart.span
    val fastest = model.fastest
    val slowest = model.segments.filter {
        it.role.isWork && !it.isStub && it.speed != null
    }.minByOrNull { it.speed!! }
    val description = listOfNotNull(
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
            axisText(axis, chart.average),
        ),
        fastest?.let { f ->
            val v = axis.of(f.speed, model.units) ?: return@let null
            stringResource(
                R.string.act_laps_chart_fastest,
                noun,
                f.number ?: 0,
                axisText(axis, v),
                vsSpoken(axis, f.vsAverage, model.units),
            )
        },
        slowest?.takeIf { it != fastest }?.let { s ->
            val v = axis.of(s.speed, model.units) ?: return@let null
            stringResource(R.string.act_laps_chart_slowest, noun, s.number ?: 0, axisText(axis, v))
        },
    ).joinToString(" ")
    val selectable = model.selectable.mapNotNull { it.number }
    val next = stringResource(R.string.act_scope_next, noun)
    val previous = stringResource(R.string.act_scope_previous, noun)
    val actions = listOf(
        CustomAccessibilityAction(next) {
            val target = if (selected ==
                null
            ) {
                selectable.firstOrNull()
            } else {
                selectable.firstOrNull { it > selected }
            }
            target?.let(onSelect)
            target != null
        },
        CustomAccessibilityAction(previous) {
            val target = selected?.let { s -> selectable.lastOrNull { it < s } }
            target?.let(onSelect)
            target != null
        },
    )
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
        onSelect = { index ->
            model.segments[chart.bars[index].segmentIndex].number?.let(onSelect)
        },
        actions = actions,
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
        spokenDuration(abs(delta).roundToLong().toDouble(), withSeconds = true)
    }
    return stringResource(
        if (faster) R.string.act_lap_faster_by else R.string.act_lap_slower_by,
        amount,
    )
}

/** Whether a difference of [delta] on [axis] rounds to nothing in the row ("0:00", "0.0"). */
internal fun isShownAsZero(axis: LapAxis, delta: Double): Boolean =
    axisText(axis, abs(delta)) == axisText(axis, 0.0)
