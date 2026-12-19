// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.chart.ChartBackdrop
import io.github.saltboard.core.ui.chart.DivergingBar
import io.github.saltboard.core.ui.chart.DivergingBarStyle
import io.github.saltboard.core.ui.chart.SaltboardDivergingBarChart
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.units.UnitSystem
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The laps card (docs/ux-activity-extras.md 2.4, 2.5): title, subtitle, the diverging bar chart around the average
 * and the adaptive table. Selecting a lap (bar or row) drives the whole screen's scope, like wakesurf runs.
 */

/** More rows than this collapse to the first [COLLAPSED_ROWS] and a "Show all" button. */
private const val COLLAPSE_ABOVE = 12
private const val COLLAPSED_ROWS = 10

/** One-word noun for a lap of [model] ("lap", "km", "mile", "interval"). */
@Composable
private fun lapNoun(model: LapsModel): String = when (model.kind) {
    LapCardKind.Laps -> stringResource(R.string.act_noun_lap)

    LapCardKind.Splits -> stringResource(
        model.imperial(R.string.act_noun_split, R.string.act_noun_split_mi),
    )

    LapCardKind.Intervals -> stringResource(R.string.act_noun_interval)
}

@Composable
private fun lapNounTitle(model: LapsModel): String = when (model.kind) {
    LapCardKind.Laps -> stringResource(R.string.act_noun_lap_title)

    LapCardKind.Splits -> stringResource(
        model.imperial(R.string.act_noun_split_title, R.string.act_noun_split_title_mi),
    )

    LapCardKind.Intervals -> stringResource(R.string.act_noun_interval_title)
}

/** The string resource for the card's units: [metric] or [imperial]. */
private fun LapsModel.imperial(metric: Int, imperial: Int): Int = if (units ==
    UnitSystem.Imperial
) {
    imperial
} else {
    metric
}

/** A value in the axis unit as text: `7:41` for paces, `27.2` for km/h or mph. */
private fun axisText(axis: LapAxis, value: Double): String =
    if (axis == LapAxis.Speed) Format.decimal(value) else ActivityFormat.minutesSeconds(value)

/** "−0:43" / "+0:20" (true minus sign), or "+1.2" km/h or mph. */
private fun signedText(axis: LapAxis, delta: Double): String {
    val sign = if (delta < -1e-9) "−" else "+"
    return sign + axisText(axis, abs(delta))
}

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

        repeat != null -> stringResource(
            R.string.act_intervals_repeat,
            model.workCount,
            distanceText(repeat, model.lengthUnits),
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

/** "100 m", "1 km", "1.50 km"; "1 mi", "0.25 mi", "328 ft" in imperial [units]. */
private fun distanceText(meters: Double, units: UnitSystem): String =
    ActivityFormat.distance(meters, units)?.let {
        val whole = units.distance(meters)
        if (it.unit == units.distanceUnit.symbol && abs(whole - whole.roundToInt()) < 1e-6) {
            Bidi.isolate("${Format.integer(whole)} ${it.unit}")
        } else {
            Bidi.isolate("${it.number} ${it.unit}")
        }
    } ?: ""

/** Units of lap distances: the card's, except pool swims, which stay in the pool's meters. */
private val LapsModel.lengthUnits: UnitSystem
    get() = if (columns == LapColumns.Pool) UnitSystem.Metric else units

@Composable
private fun lapsSubtitle(model: LapsModel): String {
    val source = when {
        model.columns == LapColumns.Pool -> model.poolLengthMeters?.let {
            stringResource(R.string.act_laps_pool, distanceText(it, UnitSystem.Metric))
        }

        model.columns == LapColumns.Workout -> stringResource(R.string.act_laps_workout)

        model.computed -> stringResource(R.string.act_splits_computed)

        model.autoLapMeters != null -> stringResource(
            R.string.act_laps_auto,
            distanceText(model.autoLapMeters, model.units),
        )

        else -> stringResource(R.string.act_laps_button)
    }
    val hint = when {
        model.columns == LapColumns.Pool -> stringResource(R.string.act_laps_tap_interval)

        model.kind == LapCardKind.Splits -> stringResource(
            model.imperial(R.string.act_laps_tap_km, R.string.act_laps_tap_mi),
        )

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
                    R.string.act_laps_chart_speed
                } else {
                    R.string.act_laps_chart_pace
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
                vsSpoken(axis, f.vsAverage),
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

/** "43 seconds faster than average" style text for TalkBack (time written as m:ss). */
@Composable
private fun vsSpoken(axis: LapAxis, delta: Double?): String {
    if (delta == null || abs(delta) < 0.5) return stringResource(R.string.act_lap_same_as_avg)
    val faster = if (axis.lowerIsFaster) delta < 0 else delta > 0
    val amount = axisText(axis, abs(delta))
    return stringResource(
        if (faster) R.string.act_lap_faster_by else R.string.act_lap_slower_by,
        amount,
    )
}

/** A table cell: text, weight and whether it is the row's main value. */
private data class Cell(val text: String, val weight: Float = 1f)

@Composable
private fun headers(model: LapsModel): List<Cell> = when (model.columns) {
    LapColumns.UniformPace -> listOf(
        Cell(
            stringResource(
                if (model.kind ==
                    LapCardKind.Splits
                ) {
                    model.imperial(R.string.act_col_km, R.string.act_col_mi)
                } else {
                    R.string.act_col_lap
                },
            ),
            1.4f,
        ),
        Cell(
            stringResource(model.imperial(R.string.act_col_pace_km, R.string.act_col_pace_mi)),
        ),
        Cell(stringResource(R.string.act_col_vs_avg)),
        Cell(stringResource(R.string.act_col_avg_hr)),
    )

    LapColumns.MixedPace -> listOf(
        Cell(stringResource(R.string.act_col_lap), 0.8f),
        Cell(stringResource(R.string.act_col_dist)),
        Cell(stringResource(R.string.act_col_time)),
        // The /100 m header takes the 100 in the locale's digits; the others ignore the argument.
        Cell(
            stringResource(
                if (model.axis ==
                    LapAxis.PacePer100m
                ) {
                    R.string.act_col_pace_100m
                } else {
                    model.imperial(R.string.act_col_pace_km, R.string.act_col_pace_mi)
                },
                Format.integer(100),
            ),
        ),
        Cell(stringResource(R.string.act_col_avg_hr)),
    )

    LapColumns.Cycling -> listOfNotNull(
        Cell(stringResource(R.string.act_col_lap), 0.8f),
        Cell(stringResource(R.string.act_col_dist)),
        Cell(stringResource(R.string.act_col_time)),
        Cell(stringResource(model.imperial(R.string.act_col_kmh, R.string.act_col_mph))),
        if (model.hasPower) Cell(stringResource(R.string.act_col_avg_w)) else null,
    )

    LapColumns.WalkHike -> listOf(
        Cell(
            stringResource(
                if (model.kind ==
                    LapCardKind.Splits
                ) {
                    model.imperial(R.string.act_col_km, R.string.act_col_mi)
                } else {
                    R.string.act_col_lap
                },
            ),
            0.8f,
        ),
        Cell(stringResource(R.string.act_col_time)),
        Cell(stringResource(R.string.act_col_elev), 1.4f),
        Cell(stringResource(R.string.act_col_avg_hr)),
    )

    LapColumns.Pool -> listOf(
        Cell(stringResource(R.string.act_col_interval), 1.4f),
        Cell(stringResource(R.string.act_col_time)),
        Cell(stringResource(R.string.act_col_vs_avg)),
        Cell(stringResource(R.string.act_col_swolf)),
    )

    LapColumns.Workout -> listOf(
        Cell(stringResource(R.string.act_col_step), 1.6f),
        Cell(stringResource(R.string.act_col_dist)),
        Cell(stringResource(R.string.act_col_time)),
        Cell(
            stringResource(
                if (model.axis ==
                    LapAxis.Speed
                ) {
                    model.imperial(R.string.act_col_kmh, R.string.act_col_mph)
                } else {
                    R.string.act_col_pace
                },
            ),
        ),
    )
}

private const val MISSING = "–"

/** The value cells of [seg] after the leading cell, matching [headers]. */
private fun valueCells(model: LapsModel, seg: LapSegment): List<String> {
    val axis = model.axis
    val pace = axis.of(seg.speed, model.units)?.let { axisText(axis, it) } ?: MISSING
    val time = seg.seconds?.let(Format::clock) ?: MISSING
    val dist = seg.distanceMeters?.let { distanceText(it, model.lengthUnits) } ?: MISSING
    val hr = seg.avgHr?.let(Format::integer) ?: MISSING
    val vs = seg.vsAverage?.let { signedText(axis, it) } ?: MISSING
    return when (model.columns) {
        LapColumns.UniformPace -> listOf(pace, vs, hr)

        LapColumns.MixedPace -> listOf(dist, time, pace, hr)

        LapColumns.Cycling -> listOfNotNull(
            dist,
            time,
            pace,
            if (model.hasPower) {
                seg.power?.let(Format::integer) ?: MISSING
            } else {
                null
            },
        )

        LapColumns.WalkHike -> listOf(time, climbText(seg, model.units), hr)

        LapColumns.Pool -> listOf(time, vs, seg.swolf?.let(Format::integer) ?: MISSING)

        LapColumns.Workout -> listOf(dist, time, if (seg.role.isWork) pace else "")
    }
}

/** "12 / 8 m" or "39 / 26 ft": a lap's ascent and descent in [units]. */
private fun climbText(seg: LapSegment, units: UnitSystem): String {
    val up = Format.elevationMeasure((seg.ascent ?: 0).toDouble(), units)
    val down = Format.elevationMeasure((seg.descent ?: 0).toDouble(), units)
    return "${up.number} / ${down.text}"
}

@Composable
private fun LapTable(
    model: LapsModel,
    color: Color,
    accent: Color,
    selected: Int?,
    onSelect: (Int) -> Unit,
) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<Int?>(null) }
    val large = LocalDensity.current.fontScale > 1.3f
    val head = headers(model)
    val rows = if (!showAll &&
        model.segments.size > COLLAPSE_ABOVE
    ) {
        model.segments.take(COLLAPSED_ROWS)
    } else {
        model.segments
    }
    Column {
        if (!large) {
            TableRow(
                Modifier.padding(
                    horizontal = SaltboardSpacing.cardPadding,
                ).heightIn(min = 32.dp).clearAndSetSemantics {
                },
            ) {
                head.forEachIndexed { i, cell ->
                    Text(
                        cell.text,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(cell.weight),
                    )
                }
                if (model.columns == LapColumns.Pool) Box(Modifier.width(40.dp))
            }
        }
        rows.forEach { seg ->
            when {
                model.columns == LapColumns.Pool && seg.role == SegmentRole.Rest -> RestDivider(seg)

                else -> {
                    LapRow(
                        model, seg, head, color, accent,
                        selected == seg.number && seg.number != null, large,
                        expanded = expanded == seg.index,
                        onToggleLengths = {
                            expanded =
                                if (expanded == seg.index) null else seg.index
                        },
                        onSelect = onSelect,
                    )
                    if (expanded == seg.index) seg.lengths.forEach { LengthRowItem(it, head) }
                }
            }
        }
        if (!showAll && model.segments.size > COLLAPSE_ABOVE) {
            TextButton(
                onClick = { showAll = true },
                shapes = saltboardButtonShapes(),
                modifier = Modifier.padding(horizontal = SaltboardSpacing.xs),
            ) {
                Text(
                    pluralStringResource(
                        R.plurals.act_laps_show_all,
                        model.segments.size,
                        model.segments.size,
                    ),
                )
            }
        }
    }
}

@Composable
private fun TableRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        content = content,
    )
}

@Composable
private fun LapRow(
    model: LapsModel,
    seg: LapSegment,
    head: List<Cell>,
    color: Color,
    accent: Color,
    isSelected: Boolean,
    large: Boolean,
    expanded: Boolean,
    onToggleLengths: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val number = seg.number
    val work = seg.role.isWork
    val workout = model.columns == LapColumns.Workout
    val values = valueCells(model, seg)
    val baseStyle = if (workout &&
        !work
    ) {
        MaterialTheme.typography.bodyMedium
    } else {
        MaterialTheme.typography.bodyLarge
    }
    val style = baseStyle.tabularNumbers().let {
        if (isSelected) it.copy(fontWeight = FontWeight.SemiBold) else it
    }
    val textColor = if (workout &&
        !work
    ) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val spoken = rowDescription(model, seg)
    val selectedLabel = stringResource(R.string.act_run_selected)
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (isSelected) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
            )
            .then(
                if (number !=
                    null
                ) {
                    Modifier.clickable(role = Role.Button) { onSelect(number) }
                } else {
                    Modifier
                },
            )
            .heightIn(min = if (workout && !work) 36.dp else 48.dp)
            .padding(horizontal = SaltboardSpacing.cardPadding, vertical = SaltboardSpacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).clearAndSetSemantics {
                contentDescription = spoken
                if (isSelected) stateDescription = selectedLabel
            },
        ) {
            TableRow(Modifier) {
                Row(
                    Modifier.weight(head.first().weight),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
                ) {
                    LeadingCell(model, seg, color, accent, style, textColor)
                }
                if (!large) {
                    values.forEachIndexed { i, text ->
                        Text(
                            text,
                            style = style,
                            color = textColor,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.weight(head.getOrNull(i + 1)?.weight ?: 1f),
                        )
                    }
                } else {
                    Text(
                        values.firstOrNull().orEmpty(),
                        style = style,
                        color = textColor,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (large && values.size > 1) {
                Text(
                    values.drop(1).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 36.dp),
                )
            }
        }
        if (model.columns == LapColumns.Pool) {
            IconButton(
                onClick = onToggleLengths,
                shapes = saltboardIconButtonShapes(),
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.act_laps_hide_lengths else R.string.act_laps_show_lengths,
                    ),
                )
            }
        }
    }
}

/** Number disc (laps, km, intervals) or the step name (workouts), plus "★ Fastest" / the stub's distance. */
@Composable
private fun LeadingCell(
    model: LapsModel,
    seg: LapSegment,
    color: Color,
    accent: Color,
    style: TextStyle,
    textColor: Color,
) {
    if (model.columns == LapColumns.Workout) {
        val name = seg.stepName ?: stepRoleName(seg.role)
        val text =
            seg.stepOrdinal?.let { stringResource(R.string.act_step_numbered, it, name) } ?: name
        Text(text, style = style, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }
    val label = Format.integer(seg.number ?: (seg.index + 1))
    val disc = if (seg.isFastest) accent else color
    Box(
        Modifier.size(28.dp).clip(SaltboardCorners.Circle).background(disc),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
            color = if (disc.luminance() > 0.45f) Color.Black else Color.White,
        )
    }
    when {
        seg.isFastest -> Text(
            "★ " + stringResource(R.string.act_laps_fastest),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )

        model.columns == LapColumns.Pool -> seg.distanceMeters?.let {
            Text(
                distanceText(it, UnitSystem.Metric),
                style = style,
                color = textColor,
                maxLines = 1,
            )
        }

        seg.isStub && model.columns == LapColumns.UniformPace -> seg.distanceMeters?.let {
            Text(
                distanceText(it, model.units),
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun stepRoleName(role: SegmentRole): String = stringResource(
    when (role) {
        SegmentRole.WarmUp -> R.string.act_step_warmup
        SegmentRole.CoolDown -> R.string.act_step_cooldown
        SegmentRole.Recovery -> R.string.act_step_recovery
        SegmentRole.Rest -> R.string.act_step_rest
        SegmentRole.Work -> R.string.act_step_work
    },
)

/** "Lap 8, fastest, 1 km, 7:41 /km, 43 seconds faster than average, heart rate 158" (2.5). */
@Composable
private fun rowDescription(model: LapsModel, seg: LapSegment): String {
    val noun = lapNounTitle(model)
    val axis = model.axis
    val name = if (model.columns == LapColumns.Workout) {
        seg.stepName ?: stepRoleName(seg.role)
    } else {
        "$noun ${Format.integer(seg.number ?: (seg.index + 1))}"
    }
    val pace = axis.of(seg.speed, model.units)?.let { v ->
        when (axis) {
            LapAxis.Pace -> spokenMeasure(Measure(axisText(axis, v), model.units.paceUnit))
            LapAxis.PacePer100m -> axisText(axis, v) + " " + Format.perMetersSymbol(100)
            LapAxis.Speed -> spokenMeasure(Measure(axisText(axis, v), model.units.speedUnit))
        }
    }
    return listOfNotNull(
        name,
        if (seg.isFastest) stringResource(R.string.act_laps_fastest).lowercase() else null,
        seg.distanceMeters?.let { distanceText(it, model.lengthUnits) },
        seg.seconds?.let(Format::clock)?.takeIf { model.columns != LapColumns.UniformPace },
        pace,
        if (seg.vsAverage != null) vsSpoken(axis, seg.vsAverage) else null,
        seg.avgHr?.let { stringResource(R.string.act_lap_hr_spoken, it) },
    ).joinToString(", ")
}

/** Non-interactive "Rest 0:30" divider between pool intervals. */
@Composable
private fun RestDivider(seg: LapSegment) {
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = 32.dp,
        ).padding(start = 52.dp, end = SaltboardSpacing.cardPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        Text(
            stringResource(R.string.act_lap_rest, seg.seconds?.let(Format::clock) ?: MISSING),
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** A pool length under its expanded interval: 32 dp, time, stroke-free, SWOLF. */
@Composable
private fun LengthRowItem(length: LengthRow, head: List<Cell>) {
    TableRow(
        Modifier.heightIn(min = 32.dp).padding(
            start = 52.dp,
            end =
                SaltboardSpacing.cardPadding + 40.dp + SaltboardSpacing.xs,
        ),
    ) {
        val style = MaterialTheme.typography.bodyMedium.tabularNumbers()
        val c = MaterialTheme.colorScheme.onSurfaceVariant
        Text(
            stringResource(R.string.act_lap_length, length.number),
            style = style,
            color = c,
            modifier = Modifier.weight(head[0].weight),
        )
        Text(
            length.seconds?.let(Format::clock) ?: MISSING,
            style = style,
            color = c,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(head[1].weight),
        )
        Box(Modifier.weight(head[2].weight))
        Text(
            length.swolf?.let(Format::integer) ?: MISSING,
            style = style,
            color = c,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(head[3].weight),
        )
    }
}
