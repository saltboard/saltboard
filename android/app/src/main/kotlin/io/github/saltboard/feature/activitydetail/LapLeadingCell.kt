// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers

/** The smallest number disc, and the room a long number keeps at its sides together. */
private val DISC = 28.dp
private val DISC_PADDING = 4.dp

/**
 * The leading cell's row: at a [large] font what does not fit beside the number goes under it, as
 * does a pool's distance with [distanceBelow].
 */
@Composable
internal fun LeadingRow(
    modifier: Modifier,
    large: Boolean,
    distanceBelow: Boolean,
    content: @Composable () -> Unit,
) {
    val spacing = Arrangement.spacedBy(SaltboardSpacing.xs)
    val center = Alignment.CenterVertically
    when {
        distanceBelow -> Column(modifier) { content() }

        large -> FlowRow(
            modifier,
            horizontalArrangement = spacing,
            itemVerticalAlignment = center,
        ) {
            content()
        }

        else -> Row(modifier, horizontalArrangement = spacing, verticalAlignment = center) {
            content()
        }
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
        style = discStyle(),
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
 * Number disc (laps, splits, intervals) or the step name (workouts), plus a pool interval's
 * distance, "★ Fastest" or the stub's distance, on at most [maxLines] lines. Without [showMark]
 * the fastest lap's mark is drawn under the row.
 */
@Composable
internal fun LeadingCell(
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
        model.columns == LapColumns.Pool -> seg.distanceMeters?.let {
            Text(
                model.distanceText(it),
                style = style,
                color = textColor,
                maxLines = maxLines,
            )
        }

        seg.isFastest -> if (showMark) FastestMark(maxLines)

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
internal fun discNumber(seg: LapSegment): Int = seg.number ?: (seg.index + 1)

/** The fastest lap's mark: a star and the word, never the colour alone. */
@Composable
internal fun FastestMark(maxLines: Int) {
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
internal fun leadingWidth(rowWidth: Dp, head: List<Cell>, values: Int): Dp {
    val first = head.first().weight
    val others = (1..values).sumOf { (head.getOrNull(it)?.weight ?: 1f).toDouble() }.toFloat()
    return (rowWidth - SaltboardSpacing.xs * values) * (first / (first + others))
}

/** Whether [FastestMark] stands whole on one line beside the disc of [number] in [width]. */
@Composable
internal fun fastestMarkFits(number: Int, width: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val mark = measurer.measure(
        fastestMarkText(),
        MaterialTheme.typography.labelMedium,
        softWrap = false,
    )
    val digits = measurer.measure(Format.integer(number), discStyle(), softWrap = false)
    return with(LocalDensity.current) {
        discWidth(digits) + SaltboardSpacing.xs + mark.size.width.toDp() <= width
    }
}

/**
 * The width a pool's widest interval needs for its distance beside its number, in the bold text of
 * a selected row: every row then breaks the same way, and selecting one moves nothing. Zero for
 * other tables.
 */
@Composable
internal fun poolLeadingWidth(model: LapsModel): Dp {
    if (model.columns != LapColumns.Pool) return 0.dp
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val disc = discStyle()
    val bold = MaterialTheme.typography.bodyLarge.tabularNumbers()
        .copy(fontWeight = FontWeight.SemiBold)
    return remember(model, measurer, density, disc, bold) {
        val work = model.segments.filter { it.role.isWork }
        val digits = measurer.measure(
            Format.integer(work.maxOfOrNull(::discNumber) ?: 0),
            disc,
            softWrap = false,
        )
        val distance = work.mapNotNull { it.distanceMeters }.distinct().maxOfOrNull {
            measurer.measure(model.distanceText(it), bold, softWrap = false).size.width
        } ?: 0
        with(density) { discWidth(digits) + SaltboardSpacing.xs + distance.toDp() }
    }
}

@Composable
private fun discStyle(): TextStyle = MaterialTheme.typography.labelLarge.tabularNumbers()

/** The width of a [NumberDisc] whose number measures [digits]. */
private fun Density.discWidth(digits: TextLayoutResult): Dp =
    maxOf(DISC, digits.size.height.toDp(), digits.size.width.toDp() + DISC_PADDING)
