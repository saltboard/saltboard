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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.currentFontScale
import io.github.saltboard.core.ui.session.SESSION_PAGE_WIDTH
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.unbrokenUnit
import io.github.saltboard.core.ui.windowWidthDp

/** A table cell: text, weight and whether it is the row's main value. */
internal data class Cell(val text: String, val weight: Float = 1f)

/**
 * The pace column's header: "Pace /100 m" or "Pace /100 yd" for open-water swims (a pool's table
 * has no pace column) and "Split /500 m" for rowing (rowers call the pace per 500 m the split, and
 * "pace" reads as stroke rate to them in some languages), the meters in the locale's digits
 * ([LapAxis.per]), otherwise "Pace /km" or "Pace /mi" by the units.
 */
@Composable
private fun paceHeader(model: LapsModel): Cell = Cell(paceHeaderText(model), paceWeight(model))

/**
 * The pace column's weight: wider for a pace per a fixed length, whose header ("Split /500 m") is
 * longer than "Pace /km" and must stay whole on a 360 dp phone.
 */
private fun paceWeight(model: LapsModel): Float = if (model.axis.per != null) 1.3f else 1f

@Composable
private fun paceHeaderText(model: LapsModel): String {
    val title = when (model.axis) {
        LapAxis.PacePer500m -> R.string.act_col_split_per_meters
        LapAxis.PacePer100m -> R.string.act_col_pace_per_meters
        LapAxis.PacePer100yd -> R.string.act_col_pace_per_yards
        else -> model.imperial(R.string.act_col_pace_km, R.string.act_col_pace_mi)
    }
    val text = model.axis.per?.let { stringResource(title, Format.integer(it.count)) }
        ?: stringResource(title)
    return unbrokenUnit(text)
}

/** "km/h" or "mph". */
@Composable
private fun speedHeaderText(model: LapsModel): String =
    unbrokenUnit(stringResource(model.imperial(R.string.act_col_kmh, R.string.act_col_mph)))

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
        paceHeader(model),
        Cell(stringResource(R.string.act_col_vs_avg)),
        Cell(stringResource(R.string.act_col_avg_hr)),
    )

    LapColumns.MixedPace -> listOf(
        Cell(stringResource(R.string.act_col_lap), 0.8f),
        Cell(stringResource(R.string.act_col_dist)),
        Cell(stringResource(R.string.act_col_time)),
        paceHeader(model),
        Cell(stringResource(R.string.act_col_avg_hr)),
    )

    LapColumns.Cycling -> listOfNotNull(
        Cell(stringResource(R.string.act_col_lap), 0.8f),
        Cell(stringResource(R.string.act_col_dist)),
        Cell(stringResource(R.string.act_col_time)),
        Cell(speedHeaderText(model)),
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
            if (model.axis == LapAxis.Speed) {
                speedHeaderText(model)
            } else {
                stringResource(R.string.act_col_pace)
            },
        ),
    )
}

@Composable
internal fun LapTable(model: LapsModel, color: Color, accent: Color, selected: Int?) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf<Int?>(null) }
    val large = wrapsRows()
    val head = headers(model)
    val poolLeading = poolLeadingWidth(model)
    val folded = !showAll && model.segments.size > COLLAPSE_ABOVE
    val rows = if (folded) {
        foldedRows(model.segments) { selected != null && it.number == selected }
    } else {
        model.segments
    }
    Column {
        HeaderRow(model, large)
        rows.forEach { seg ->
            when {
                model.columns == LapColumns.Pool && seg.role == SegmentRole.Rest -> RestDivider(seg)

                else -> {
                    LapRow(
                        model, seg, head, poolLeading, color, accent,
                        selected == seg.number && seg.number != null, large,
                        expanded = expanded == seg.index,
                        onToggleLengths = {
                            expanded =
                                if (expanded == seg.index) null else seg.index
                        },
                    )
                    if (expanded == seg.index) {
                        seg.lengths.forEach { LengthRowItem(it, head, large) }
                    }
                }
            }
        }
        if (folded) {
            ShowAllButton(model.segments.size) { showAll = true }
        }
    }
}

/** "Show all (42)" under the first rows of a long table; opens the others in place. */
@Composable
internal fun ShowAllButton(count: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        shapes = saltboardButtonShapes(),
        modifier = Modifier.padding(horizontal = SaltboardSpacing.xs),
    ) {
        Text(stringResource(R.string.act_laps_show_all, count))
    }
}

/** Behind the row of the lap or wave that is chosen with the chips. */
@Composable
internal fun selectedRowColor(isSelected: Boolean): Color =
    if (isSelected) SaltboardTheme.topics.inner.container else Color.Transparent

/**
 * The column labels ([headers]); hidden from TalkBack, which reads each row in full. A [large] row
 * shows its first two columns on the first line and wraps the others under it with their labels
 * ([LapRow]), so the header names only those two.
 */
@Composable
internal fun HeaderRow(model: LapsModel, large: Boolean) {
    val all = headers(model)
    val head = if (large) listOf(all[0], all[1].copy(weight = 1f)) else all
    TableRow(
        Modifier
            .padding(horizontal = SaltboardSpacing.cardPadding)
            .heightIn(min = 32.dp)
            .clearAndSetSemantics {},
    ) {
        head.forEachIndexed { i, cell ->
            // A header wraps ("Split" over "/500 m") rather than lose its unit in a narrow column.
            WholeWordsText(
                cell.text,
                MaterialTheme.typography.bodyMedium.copy(
                    textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                ),
                Modifier.weight(cell.weight),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (model.columns == LapColumns.Pool) Box(Modifier.width(LENGTHS_BUTTON))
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
 * The laps card (docs/ux-activity-extras.md 2.4, 2.5): title, subtitle, the diverging bar chart
 * around the average and the adaptive table. They are read here; the chips ([ScopeBar]) choose a
 * lap, and its bar and row are marked.
 */

/** More rows than this collapse to the first [COLLAPSED_ROWS] and a "Show all" button. */
internal const val COLLAPSE_ABOVE = 12

private const val COLLAPSED_ROWS = 10

/**
 * Whether a row takes more than one line: where the columns would be too narrow for their words,
 * with large text or on a small phone.
 */
@Composable
internal fun wrapsRows(): Boolean {
    val page = minOf(windowWidthDp(), SESSION_PAGE_WIDTH.value)
    return CompactLayout.effectiveWidthDp(page, currentFontScale()) <
        CompactLayout.SHARED_ROW_FROM_DP
}

/** The first [rows] of a long table, and the marked one also when it comes later. */
internal fun <T> foldedRows(rows: List<T>, isMarked: (T) -> Boolean): List<T> =
    rows.filterIndexed { i, row -> i < COLLAPSED_ROWS || isMarked(row) }
