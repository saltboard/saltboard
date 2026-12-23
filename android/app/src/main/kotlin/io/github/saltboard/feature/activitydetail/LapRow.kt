// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.components.saltboardIconButtonShapes
import io.github.saltboard.core.ui.map.TrackGeometry
import io.github.saltboard.core.ui.spokenBpm
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenPacePerLength
import io.github.saltboard.core.ui.spokenWatts
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.units.UnitSystem
import kotlin.math.abs

/** The smallest number disc, and the room a long number keeps at its sides together. */
private val DISC = 28.dp
private val DISC_PADDING = 4.dp

/** The button that opens a pool interval's lengths: a full touch target (design.md 8). */
internal val LENGTHS_BUTTON = 48.dp

@Composable
internal fun LapRow(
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
    val hasGps = remember(seg) { TrackGeometry.validPoints(seg.lats, seg.lons).isNotEmpty() }
    val clickLabel = scopeRowClickLabel(isSelected, hasGps)
    // At a large font the leading cell's text wraps instead of being cut.
    val maxLines = if (large) Int.MAX_VALUE else 1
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
                    Modifier
                        .clickable(onClickLabel = clickLabel, role = Role.Button) {
                            onSelect(number)
                        }
                        .semantics { selected = isSelected }
                } else {
                    Modifier
                },
            )
            .heightIn(min = if (workout && !work) 36.dp else 48.dp)
            .padding(horizontal = SaltboardSpacing.cardPadding, vertical = SaltboardSpacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val marked = seg.isFastest && !workout
        val cells: @Composable (Boolean) -> Unit = { markBelow ->
            Column {
                TableRow(Modifier) {
                    val wraps = large || model.columns == LapColumns.Pool
                    LeadingRow(Modifier.weight(head.first().weight), wraps) {
                        LeadingCell(
                            model,
                            seg,
                            color,
                            accent,
                            style,
                            textColor,
                            maxLines,
                            showMark = marked && !markBelow,
                        )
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
                    LabelledValues(head.drop(2), values.drop(1))
                }
                if (markBelow) FastestMark(maxLines = 1)
            }
        }
        val cellsModifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = spoken }
        if (marked && !large) {
            // The mark goes under the row where the lap column is too narrow for its words.
            BoxWithConstraints(cellsModifier) {
                val leading = leadingWidth(maxWidth, head, values.size)
                cells(!fastestMarkFits(discNumber(seg), leading))
            }
        } else {
            Box(cellsModifier) { cells(false) }
        }
        if (model.columns == LapColumns.Pool) {
            IconButton(
                onClick = onToggleLengths,
                shapes = saltboardIconButtonShapes(),
                modifier = Modifier.size(LENGTHS_BUTTON),
            ) {
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.act_laps_hide_lengths else R.string.act_laps_show_lengths,
                        rowName(model, seg),
                    ),
                )
            }
        }
    }
}

/**
 * What a tap on a lap or run row does, for TalkBack: shows it on the map (only its details when it
 * has no GPS point to draw), or shows the whole activity again when it [isSelected].
 */
@Composable
internal fun scopeRowClickLabel(isSelected: Boolean, hasGps: Boolean): String = stringResource(
    when {
        isSelected -> R.string.act_lap_show_whole
        hasGps -> R.string.act_lap_show_on_map
        else -> R.string.act_stat_info_action
    },
)

/**
 * The wrapped values of a row at a large font: "vs avg −0:29 · Avg HR 147". The table's header
 * covers only the first two columns there, so each of the [values] carries its own column label
 * ([columns]). A line breaks only between the values, so a label stays whole and with its value;
 * one wider than the line wraps between its words. In Arabic the value stays one run.
 */
@Composable
private fun LabelledValues(columns: List<Cell>, values: List<String>) {
    val items = columns.zip(values).filter { (_, value) -> value.isNotEmpty() }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
        items.forEachIndexed { i, (column, value) ->
            val dot = if (i < items.lastIndex) "\u00A0·" else ""
            Text(
                "${column.text}\u00A0${Bidi.isolate(value)}$dot",
                style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The leading cell's row; when it [wraps] (a large font, or a pool's distance: "100 yd" is a long
 * word in some languages) what does not fit beside the number goes under it.
 */
@Composable
private fun LeadingRow(modifier: Modifier, wraps: Boolean, content: @Composable () -> Unit) {
    val spacing = Arrangement.spacedBy(SaltboardSpacing.xs)
    val center = Alignment.CenterVertically
    if (wraps) {
        FlowRow(modifier, horizontalArrangement = spacing, itemVerticalAlignment = center) {
            content()
        }
    } else {
        Row(modifier, verticalAlignment = center, horizontalArrangement = spacing) { content() }
    }
}

/**
 * The [number] of a lap or run on a disc of [color], 28 dp or as large as the measured number needs
 * at a larger font; a long number widens it, so no digit is cut.
 */
@Composable
internal fun NumberDisc(number: Int, color: Color) {
    Text(
        Format.integer(number),
        style = MaterialTheme.typography.labelLarge.tabularNumbers(),
        color = if (color.luminance() > 0.45f) Color.Black else Color.White,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(SaltboardCorners.Circle)
            .background(color)
            .layout { measurable, _ ->
                val text = measurable.measure(Constraints())
                val height = maxOf(DISC.roundToPx(), text.height)
                val width = maxOf(height, text.width + DISC_PADDING.roundToPx())
                layout(width, height) {
                    text.place((width - text.width) / 2, (height - text.height) / 2)
                }
            },
    )
}

/**
 * Number disc (laps, splits, intervals) or the step name (workouts), plus "★ Fastest" / the stub's
 * distance, on at most [maxLines] lines. Without [showMark] the fastest lap's mark is drawn under
 * the row.
 */
@Composable
private fun LeadingCell(
    model: LapsModel,
    seg: LapSegment,
    color: Color,
    accent: Color,
    style: TextStyle,
    textColor: Color,
    maxLines: Int,
    showMark: Boolean,
) {
    if (model.columns == LapColumns.Workout) {
        val name = seg.stepName ?: stepRoleName(seg.role)
        val text =
            seg.stepOrdinal?.let { stringResource(R.string.act_step_numbered, it, name) } ?: name
        Text(
            text,
            style = style,
            color = textColor,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    NumberDisc(discNumber(seg), if (seg.isFastest) accent else color)
    when {
        seg.isFastest -> if (showMark) FastestMark(maxLines)

        model.columns == LapColumns.Pool -> seg.distanceMeters?.let {
            Text(
                model.distanceText(it),
                style = style,
                color = textColor,
                maxLines = maxLines,
            )
        }

        seg.isStub && model.columns == LapColumns.UniformPace -> seg.distanceMeters?.let {
            Text(
                model.distanceText(it),
                style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = maxLines,
            )
        }
    }
}

/** The number on the disc of [seg]: its own, else its place in the list. */
private fun discNumber(seg: LapSegment): Int = seg.number ?: (seg.index + 1)

/** The fastest lap's mark: a star and the word, never the colour alone. */
@Composable
private fun FastestMark(maxLines: Int) {
    Text(
        fastestMarkText(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = maxLines,
    )
}

@Composable
private fun fastestMarkText(): String = "★ " + stringResource(R.string.act_laps_fastest)

/** The width of the leading cell in a row [rowWidth] wide with [values] cells after it. */
private fun leadingWidth(rowWidth: Dp, head: List<Cell>, values: Int): Dp {
    val first = head.first().weight
    val others = (1..values).sumOf { (head.getOrNull(it)?.weight ?: 1f).toDouble() }.toFloat()
    return (rowWidth - SaltboardSpacing.xs * values) * (first / (first + others))
}

/** Whether [FastestMark] stands whole on one line beside the disc of [number] in [width]. */
@Composable
private fun fastestMarkFits(number: Int, width: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val mark = measurer.measure(
        fastestMarkText(),
        MaterialTheme.typography.labelMedium,
        softWrap = false,
    )
    val digits = measurer.measure(
        Format.integer(number),
        MaterialTheme.typography.labelLarge.tabularNumbers(),
        softWrap = false,
    )
    return with(LocalDensity.current) {
        val disc = maxOf(DISC, digits.size.height.toDp(), digits.size.width.toDp() + DISC_PADDING)
        disc + SaltboardSpacing.xs + mark.size.width.toDp() <= width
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

/**
 * "Lap 8, fastest, 1 kilometer, 7:41 per kilometer, 29 seconds faster than average, heart rate
 * 147 beats per minute" (docs/ux-activity-extras.md 2.5): every unit in words, a lap's time as a duration,
 * and the value only its table shows ([columnFact]).
 */
@Composable
private fun rowDescription(model: LapsModel, seg: LapSegment): String {
    val axis = model.axis
    val pace = axis.of(seg.speed, model.units)?.let { v ->
        when (axis) {
            LapAxis.Pace -> spokenMeasure(Measure(axisText(axis, v), model.units.paceUnit))

            // In words, never the symbol: TalkBack reads "/100 m" as a slash and letters.
            LapAxis.PacePer100m, LapAxis.PacePer100yd, LapAxis.PacePer500m ->
                axis.per?.let { spokenPacePerLength(axisText(axis, v), it) }

            LapAxis.Speed -> spokenMeasure(Measure(axisText(axis, v), model.units.speedUnit))
        }
    }
    return listOfNotNull(
        rowName(model, seg),
        if (seg.isFastest) stringResource(R.string.act_laps_fastest).lowercase() else null,
        seg.distanceMeters?.let { model.spokenDistance(it) },
        seg.seconds?.takeIf { model.columns != LapColumns.UniformPace }
            ?.let { spokenDuration(it, withSeconds = true) },
        pace,
        if (seg.vsAverage != null) vsSpoken(axis, seg.vsAverage, model.units) else null,
        seg.avgHr?.let { stringResource(R.string.act_lap_hr_spoken, spokenBpm(it)) },
        columnFact(model, seg),
    ).joinToString(", ")
}

/** "Lap 8"; in a workout "Interval 1, Run" for a numbered step, or only its name ("Warm-up"). */
@Composable
private fun rowName(model: LapsModel, seg: LapSegment): String {
    val noun = lapNounTitle(model)
    if (model.columns != LapColumns.Workout) {
        return stringResource(R.string.act_scope_entry, noun, seg.number ?: (seg.index + 1))
    }
    val step = seg.stepName ?: stepRoleName(seg.role)
    val numbered = seg.stepOrdinal?.let { stringResource(R.string.act_scope_entry, noun, it) }
    return listOfNotNull(numbered, step).joinToString(", ")
}

/**
 * The value only the table of [model]'s sport shows, in words: a ride's average power, a walk's
 * ascent and descent, a pool interval's SWOLF; null for the others.
 */
@Composable
private fun columnFact(model: LapsModel, seg: LapSegment): String? = when (model.columns) {
    LapColumns.Cycling ->
        seg.power?.takeIf { model.hasPower }
            ?.let { stringResource(R.string.act_lap_power_spoken, spokenWatts(it)) }

    LapColumns.WalkHike -> {
        val (up, down) = climb(seg, model.units)
        stringResource(R.string.act_lap_climb_spoken, spokenMeasure(up), spokenMeasure(down))
    }

    LapColumns.Pool ->
        seg.swolf?.let { "${stringResource(R.string.act_col_swolf)} ${Format.integer(it)}" }

    else -> null
}

/** Non-interactive "Rest 0:30" divider between pool intervals, read as "Rest 30 seconds". */
@Composable
internal fun RestDivider(seg: LapSegment) {
    val spoken = stringResource(
        R.string.act_lap_rest,
        seg.seconds?.let { spokenDuration(it, withSeconds = true) } ?: MISSING,
    )
    Row(
        Modifier.fillMaxWidth().heightIn(
            min = 32.dp,
        ).padding(start = 52.dp, end = SaltboardSpacing.cardPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
    ) {
        Text(
            stringResource(R.string.act_lap_rest, seg.seconds?.let(Format::clock) ?: MISSING),
            modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * A pool length under its expanded interval: 32 dp, time, stroke-free, SWOLF; read as one text,
 * "Length 1, 27 seconds, SWOLF 38". At a [large] font, without that column's header, the SWOLF
 * carries its label.
 */
@Composable
internal fun LengthRowItem(length: LengthRow, head: List<Cell>, large: Boolean) {
    val swolfLabel = stringResource(R.string.act_col_swolf)
    val spoken = listOfNotNull(
        stringResource(R.string.act_lap_length, length.number),
        length.seconds?.let { spokenDuration(it, withSeconds = true) },
        length.swolf?.let { "$swolfLabel ${Format.integer(it)}" },
    ).joinToString(", ")
    TableRow(
        Modifier.heightIn(min = 32.dp).padding(
            start = 52.dp,
            end =
                SaltboardSpacing.cardPadding + LENGTHS_BUTTON + SaltboardSpacing.xs,
        ).clearAndSetSemantics { contentDescription = spoken },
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
        if (!large) Box(Modifier.weight(head[2].weight))
        val swolfWeight = head[3].weight + if (large) head[2].weight else 0f
        val swolf = length.swolf?.let(Format::integer) ?: MISSING
        Text(
            if (large) "$swolfLabel $swolf" else swolf,
            style = style,
            color = c,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(swolfWeight),
        )
    }
}

@Composable
private fun lapNounTitle(model: LapsModel): String = when (model.kind) {
    LapCardKind.Laps -> stringResource(R.string.act_noun_lap_title)
    LapCardKind.Splits -> stringResource(R.string.act_noun_split_title)
    LapCardKind.Intervals -> stringResource(R.string.act_noun_interval_title)
}

/** The value cells of [seg] after the leading cell, matching [headers]. */
private fun valueCells(model: LapsModel, seg: LapSegment): List<String> {
    val axis = model.axis
    val pace = axis.of(seg.speed, model.units)?.let { axisText(axis, it) } ?: MISSING
    val time = seg.seconds?.let(Format::clock) ?: MISSING
    val dist = seg.distanceMeters?.let { model.distanceText(it) } ?: MISSING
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

private const val MISSING = "–"

/** "12 / 8 m" or "39 / 26 ft": a lap's ascent and descent in [units]. */
private fun climbText(seg: LapSegment, units: UnitSystem): String {
    val (up, down) = climb(seg, units)
    return "${up.number} / ${down.text}"
}

/** A lap's ascent and descent in [units]; 0 when the lap has none. */
private fun climb(seg: LapSegment, units: UnitSystem): Pair<Measure, Measure> =
    Format.elevationMeasure((seg.ascent ?: 0).toDouble(), units) to
        Format.elevationMeasure((seg.descent ?: 0).toDouble(), units)

/** "−0:43" / "+0:20" (true minus sign), or "+1.2" km/h or mph; "0:00" without a sign. */
private fun signedText(axis: LapAxis, delta: Double): String {
    val sign = when {
        isShownAsZero(axis, delta) -> ""
        delta < 0 -> "−"
        else -> "+"
    }
    return sign + axisText(axis, abs(delta))
}
