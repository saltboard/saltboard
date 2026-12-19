// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/** A table cell: text, weight and whether it is the row's main value. */
internal data class Cell(val text: String, val weight: Float = 1f)

@Composable
internal fun headers(model: LapsModel): List<Cell> = when (model.columns) {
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

@Composable
internal fun LapTable(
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
internal fun TableRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        content = content,
    )
}

/*
 * The laps card (docs/ux-activity-extras.md 2.4, 2.5): title, subtitle, the diverging bar chart around the average
 * and the adaptive table. Selecting a lap (bar or row) drives the whole screen's scope, like wakesurf runs.
 */

/** More rows than this collapse to the first [COLLAPSED_ROWS] and a "Show all" button. */
private const val COLLAPSE_ABOVE = 12

private const val COLLAPSED_ROWS = 10
